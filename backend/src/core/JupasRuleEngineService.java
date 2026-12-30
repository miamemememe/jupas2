package jupas.core;

import jupas.core.JupasBusinessConfig;
import jupas.api.JupasDtos.*;
import static jupas.api.JupasDtos.DISCLAIMER;
import jupas.data.CalculationMethod;
import jupas.data.Programme;
import jupas.data.ProgrammeWeight;
import jupas.data.CalculationMethodRepository;
import jupas.data.ProgrammeRepository;
import jupas.data.ProgrammeWeightRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

/**
 * RightPick JUPAS 确定性计分规则引擎（覆盖 jupas_calculation_methods 全部 37 种规则）
 *
 * 所有尚未确认的参数（如 12 校换算表、先加权/先挑科、HKUST 第 6 科%、指定科 X(S) 映射表等）
 * 均从配置或数据库读取；缺失时明确返回提示而不编造分数。
 */
@Service
public class JupasRuleEngineService {

    private static final List<String> DSE_GRADE_ORDER = List.of("U", "1", "2", "3", "4", "5", "5*", "5**");
    private static final Set<String> CORE_SUBJECTS = Set.of("CHI", "ENG", "MATH_CP", "LS_CSD");
    private static final Set<String> M1_M2_SET = Set.of("MATH_M1", "MATH_M2");
    private static final Set<String> MATH_ALL_SET = Set.of("MATH_CP", "MATH_M1", "MATH_M2");
    private static final Set<String> BIO_CHEM_SET = Set.of("BIO", "CHEM");

    // 特殊槽位占位符，在运行时由配置解析为具体科目集合
    private static final String POOL_M1_M2 = "@M1_M2";
    private static final String POOL_MATH_ALL = "@MATH_ALL";
    private static final String POOL_BIO_CHEM = "@BIO_CHEM";
    private static final String POOL_SCI = "@SCI";
    private static final String POOL_ELECTIVE = "@ELECTIVE";
    private static final String POOL_DESIGNATED = "@DESIGNATED";

    /**
     * 单条计分规则声明式规格
     */
    public record RuleSpec(
            int methodId,
            String name,
            List<String> compulsorySubjects,   // 固定必计科目，如 ["ENG", "MATH_CP"]
            List<String> slotPools,            // 必选池槽位（按序择优），如 ["@BIO_CHEM"] 或 ["@DESIGNATED", "@DESIGNATED"]
            int bestN,                         // 剩余最佳 N 科
            boolean onlyCategoryA,             // ID 4: 只计甲类
            boolean mathAndM1M2OnlyOne,        // ID 5: 数学与 M1/M2 只计一科
            boolean excludeM1M2,               // ID 28: 不计 M1/M2
            boolean excludeCoreFromBestN,      // ID 6: 3C+2X 剩余只取选修科
            Integer maxWeightedSubjects,       // ID 16: 最多 2 科加权
            Double fixedBonusMultiplier,       // 固定额外科系数（0.2 / 0.1 / 0.5）
            boolean usesHkust6thBonus,         // ID 10,15,16,18,21,33: 读取 hkust6thBonusRatio
            boolean usesPolyu6thBonus,         // ID 23,31: PolyU 第 6 科 10%
            RuleSpec alternativeBranch         // ID 21: 双公式取高分（E+M+Best3 或 E+M+指定科+Best2）
    ) {}

    private static final Map<Integer, RuleSpec> RULE_REGISTRY = buildRuleRegistry();

    // 在不修改 jupas_programmes 表的前提下，运行时纠偏 4 门公式 ID 与 remarkZh 不符的课程
    private static final Map<String, Integer> PROGRAMME_METHOD_OVERRIDES = Map.of(
            "JS5314", 10, // E+M+Best3 + HKUST第6科%（原表 34 多算1科）
            "JS5316", 10, // E+M+Best3 + HKUST第6科%（原表 1）
            "JS5317", 10, // E+M+Best3 + HKUST第6科%（原表 1）
            "JS6107", 2   // Best 6（官方为 1.3×Bio/Chem + Best 5 共 6 科；严格限定原始 37 规则内用 ID 2 配合 Bio/Chem×1.3 及必选门槛）
    );

    private static RuleSpec rule(
            int id, String name, List<String> comp, List<String> slots, int bestN
    ) {
        return new RuleSpec(id, name, comp, slots, bestN, false, false, false, false, null, null, false, false, null);
    }

    private static Map<Integer, RuleSpec> buildRuleRegistry() {
        Map<Integer, RuleSpec> m = new LinkedHashMap<>();
        // 1 - 5: Best N 系列
        m.put(1,  rule(1,  "Best 5", List.of(), List.of(), 5));
        m.put(2,  rule(2,  "Best 6", List.of(), List.of(), 6));
        m.put(3,  rule(3,  "Best 4", List.of(), List.of(), 4));
        m.put(4,  new RuleSpec(4,  "Best 5 只計甲類", List.of(), List.of(), 5, true, false, false, false, null, null, false, false, null));
        m.put(5,  new RuleSpec(5,  "Best 5 數學與M1/M2只計一科", List.of(), List.of(), 5, false, true, false, false, null, null, false, false, null));

        // 6 - 12: 3C+2X 与 E / E+M 系列
        m.put(6,  new RuleSpec(6,  "3C+2X", List.of("CHI", "ENG", "MATH_CP"), List.of(), 2, false, false, false, true, null, null, false, false, null));
        m.put(7,  rule(7,  "E+Best4", List.of("ENG"), List.of(), 4));
        m.put(8,  rule(8,  "E+Best5", List.of("ENG"), List.of(), 5));
        m.put(9,  rule(9,  "E+M+Best3", List.of("ENG", "MATH_CP"), List.of(), 3));
        m.put(10, new RuleSpec(10, "E+M+Best3 + HKUST第6科%", List.of("ENG", "MATH_CP"), List.of(), 3, false, false, false, false, null, null, true, false, null));
        m.put(11, new RuleSpec(11, "E+M+Best3 + 0.2×6th", List.of("ENG", "MATH_CP"), List.of(), 3, false, false, false, false, null, 0.2, false, false, null));
        m.put(12, new RuleSpec(12, "E+M+Best4 + 0.2×7th", List.of("ENG", "MATH_CP"), List.of(), 4, false, false, false, false, null, 0.2, false, false, null));

        // 13 - 18: E+M 叠加 M1/M2、选修 X、指定科 X(S) 与最多 2 科加权
        m.put(13, rule(13, "E+M+M1/M2+Best2", List.of("ENG", "MATH_CP"), List.of(POOL_M1_M2), 2));
        m.put(14, new RuleSpec(14, "E+M+M1/M2+Best3 + 0.2×7th", List.of("ENG", "MATH_CP"), List.of(POOL_M1_M2), 3, false, false, false, false, null, 0.2, false, false, null));
        m.put(15, new RuleSpec(15, "E+M+X+2S + HKUST第6科%", List.of("ENG", "MATH_CP"), List.of(POOL_ELECTIVE), 2, false, false, false, false, null, null, true, false, null));
        m.put(16, new RuleSpec(16, "E+M+X+2S 最多2科加權 + HKUST第6科%", List.of("ENG", "MATH_CP"), List.of(POOL_ELECTIVE), 2, false, false, false, false, 2, null, true, false, null));
        m.put(17, rule(17, "E+M+2X(S)+1S", List.of("ENG", "MATH_CP"), List.of(POOL_DESIGNATED, POOL_DESIGNATED), 1));
        m.put(18, new RuleSpec(18, "E+M+2X(S)+1S + HKUST第6科%", List.of("ENG", "MATH_CP"), List.of(POOL_DESIGNATED, POOL_DESIGNATED), 1, false, false, false, false, null, null, true, false, null));

        // 19 - 21: Sci 理科与双公式取优
        m.put(19, rule(19, "E+M+Sci+Best2", List.of("ENG", "MATH_CP"), List.of(POOL_SCI), 2));
        m.put(20, rule(20, "E+M/M1/M2+Sci+Best3", List.of("ENG"), List.of(POOL_MATH_ALL, POOL_SCI), 3));
        RuleSpec branch21B = new RuleSpec(21, "E+M+指定科+Best2 + HKUST第6科%", List.of("ENG", "MATH_CP"), List.of(POOL_DESIGNATED), 2, false, false, false, false, null, null, true, false, null);
        m.put(21, new RuleSpec(21, "E+M+Best3 或 E+M+指定科+Best2 + HKUST第6科%", List.of("ENG", "MATH_CP"), List.of(), 3, false, false, false, false, null, null, true, false, branch21B));

        // 22 - 30: C+E、M、Bio/Chem 组合
        m.put(22, rule(22, "C+E+Best3", List.of("CHI", "ENG"), List.of(), 3));
        m.put(23, new RuleSpec(23, "C+E+Best3 + PolyU第6科10%", List.of("CHI", "ENG"), List.of(), 3, false, false, false, false, null, 0.1, false, true, null));
        m.put(24, rule(24, "C+E+M+Best2", List.of("CHI", "ENG", "MATH_CP"), List.of(), 2));
        m.put(25, rule(25, "C+Best4", List.of("CHI"), List.of(), 4));
        m.put(26, rule(26, "M+Best4", List.of("MATH_CP"), List.of(), 4));
        m.put(27, rule(27, "M+M1/M2+Best3", List.of("MATH_CP"), List.of(POOL_M1_M2), 3));
        m.put(28, new RuleSpec(28, "C+E+M+Bio/Chem+Best2 不計M1/M2", List.of("CHI", "ENG", "MATH_CP"), List.of(POOL_BIO_CHEM), 2, false, false, true, false, null, null, false, false, null));
        m.put(29, rule(29, "C+E+M+Bio/Chem+Best1", List.of("CHI", "ENG", "MATH_CP"), List.of(POOL_BIO_CHEM), 1));
        m.put(30, rule(30, "Bio/Chem+Best4", List.of(), List.of(POOL_BIO_CHEM), 4));

        // 31 - 37: 额外第 6 科与 E+M 变体
        m.put(31, new RuleSpec(31, "Best 5 + PolyU第6科10%", List.of(), List.of(), 5, false, false, false, false, null, 0.1, false, true, null));
        m.put(32, new RuleSpec(32, "Best 5 + 0.5×6th", List.of(), List.of(), 5, false, false, false, false, null, 0.5, false, false, null));
        m.put(33, new RuleSpec(33, "E+C+Best3 + HKUST第6科%", List.of("ENG", "CHI"), List.of(), 3, false, false, false, false, null, null, true, false, null));
        m.put(34, rule(34, "E+M+Best4", List.of("ENG", "MATH_CP"), List.of(), 4));
        m.put(35, rule(35, "E+M+4S", List.of("ENG", "MATH_CP"), List.of(), 4));
        m.put(36, rule(36, "E+M+X(S)+3S", List.of("ENG", "MATH_CP"), List.of(POOL_DESIGNATED), 3));
        m.put(37, rule(37, "E+Best3", List.of("ENG"), List.of(), 3));


        return Collections.unmodifiableMap(m);
    }

    private final ProgrammeRepository programmeRepo;
    private final ProgrammeWeightRepository weightRepo;
    private final CalculationMethodRepository methodRepo;
    private final JdbcTemplate jdbcTemplate;
    private final JupasBusinessConfig config;
    private final DynamicWeightingService weightingService;
    private final AiAdviceService aiAdviceService;
    private final ProfileMatchService profileMatchService;
    private final JupasDataCacheService cacheService;

    public JupasRuleEngineService(
            ProgrammeRepository programmeRepo,
            ProgrammeWeightRepository weightRepo,
            CalculationMethodRepository methodRepo,
            JdbcTemplate jdbcTemplate,
            JupasBusinessConfig config,
            DynamicWeightingService weightingService,
            AiAdviceService aiAdviceService,
            ProfileMatchService profileMatchService,
            JupasDataCacheService cacheService
    ) {
        this.programmeRepo = programmeRepo;
        this.weightRepo = weightRepo;
        this.methodRepo = methodRepo;
        this.jdbcTemplate = jdbcTemplate;
        this.config = config;
        this.weightingService = weightingService;
        this.aiAdviceService = aiAdviceService;
        this.profileMatchService = profileMatchService;
        this.cacheService = cacheService;
    }

    public Map<String, Double> loadGradeScale(String institution) {
        return loadGradeScale(institution, "");
    }

    public Map<String, Double> loadGradeScale(String institution, String jupasCode) {
        return cacheService.getGradeScale(institution, jupasCode);
    }

    public String adjustGrade(String grade, int delta) {
        int idx = DSE_GRADE_ORDER.indexOf(grade);
        if (idx < 0) return grade;
        int next = Math.max(0, Math.min(DSE_GRADE_ORDER.size() - 1, idx + delta));
        return DSE_GRADE_ORDER.get(next);
    }

    private record CalcResult(Double total, List<CalculationStep> steps, List<String> notes) {}

    private CalcResult evaluateRuleSpec(
            RuleSpec spec,
            Programme prog,
            Map<String, String> grades,
            Map<String, Double> scale,
            Map<String, Double> weights,
            boolean weightBeforeBestN
    ) {
        List<String> notes = new ArrayList<>();

        // 若有双公式取优（ID=21），分别运算两个分支后取总分较高者
        if (spec.alternativeBranch() != null) {
            RuleSpec primaryOnly = new RuleSpec(
                    spec.methodId(), spec.name(), spec.compulsorySubjects(), spec.slotPools(), spec.bestN(),
                    spec.onlyCategoryA(), spec.mathAndM1M2OnlyOne(), spec.excludeM1M2(), spec.excludeCoreFromBestN(),
                    spec.maxWeightedSubjects(), spec.fixedBonusMultiplier(), spec.usesHkust6thBonus(),
                    spec.usesPolyu6thBonus(), null
            );
            CalcResult rA = evaluateRuleSpec(primaryOnly, prog, grades, scale, weights, weightBeforeBestN);
            CalcResult rB = evaluateRuleSpec(spec.alternativeBranch(), prog, grades, scale, weights, weightBeforeBestN);
            if (rA.total() == null && rB.total() == null) return rA;
            if (rA.total() == null) return rB;
            if (rB.total() == null) return rA;
            return (rB.total() > rA.total()) ? rB : rA;
        }

        // 1. 构建候选科目列表并应用过滤规则（只计甲类 / 不计M1M2 / 数学与M1M2只计一科）
        List<CalculationStep> pool = new ArrayList<>();
        for (Map.Entry<String, String> e : grades.entrySet()) {
            String subj = e.getKey();
            if (spec.excludeM1M2() && M1_M2_SET.contains(subj)) continue;
            if (spec.onlyCategoryA() && !config.getCategoryASubjects().isEmpty()
                    && !config.getCategoryASubjects().contains(subj)) continue;
            Double base = scale.get(e.getValue());
            if (base == null) continue;
            Double wObj = weights.get(subj);
            double w = (wObj != null) ? wObj : 1.0;
            double ws = round4(base * w);
            pool.add(new CalculationStep(subj, e.getValue(), base, w, ws, "candidate"));
        }

        Comparator<CalculationStep> cmp = weightBeforeBestN
                ? Comparator.comparingDouble((CalculationStep s) -> safeVal(s.weightedScore())).reversed()
                : Comparator.comparingDouble((CalculationStep s) -> safeVal(s.convertedScore())).reversed();

        if (spec.mathAndM1M2OnlyOne()) {
            Optional<CalculationStep> bestMath = pool.stream()
                    .filter(s -> MATH_ALL_SET.contains(s.subject()))
                    .min(cmp);
            pool.removeIf(s -> MATH_ALL_SET.contains(s.subject()));
            bestMath.ifPresent(pool::add);
        }

        List<CalculationStep> chosen = new ArrayList<>();
        Set<String> used = new HashSet<>();

        // 2. 固定必计科目（C / E / M）
        for (String reqSubj : spec.compulsorySubjects()) {
            Optional<CalculationStep> found = pool.stream()
                    .filter(s -> s.subject().equals(reqSubj) && !used.contains(s.subject()))
                    .findFirst();
            if (found.isEmpty()) {
                notes.add("缺少必计科目成绩：" + reqSubj);
                return new CalcResult(null, List.of(), notes);
            }
            CalculationStep s = found.get();
            used.add(s.subject());
            chosen.add(withRole(s, "compulsory"));
        }

        // 3. 必选槽位（M1/M2、Bio/Chem、Sci、指定科 X(S)、选修科 X）
        for (String slot : spec.slotPools()) {
            Set<String> allowed = resolvePool(slot, prog.getJupasCode(), notes);
            if (allowed == null) {
                return new CalcResult(null, List.of(), notes);
            }
            Optional<CalculationStep> pick = pool.stream()
                    .filter(s -> allowed.contains(s.subject()) && !used.contains(s.subject()))
                    .min(cmp);
            if (pick.isEmpty()) {
                notes.add("未满足必选科目槽位：" + slot);
                return new CalcResult(null, List.of(), notes);
            }
            CalculationStep s = pick.get();
            used.add(s.subject());
            chosen.add(withRole(s, "slot_" + slot.replace("@", "").toLowerCase()));
        }

        // 4. 剩余最佳 N 科（Best N / 2X / 2S / 3S / 4S）
        List<CalculationStep> remaining = pool.stream()
                .filter(s -> !used.contains(s.subject()))
                .filter(s -> !spec.excludeCoreFromBestN() || !CORE_SUBJECTS.contains(s.subject()))
                .sorted(cmp)
                .collect(Collectors.toList());

        if (remaining.size() < spec.bestN()) {
            notes.add("有效科目数量不足（需 " + spec.bestN() + " 科剩余科目，当前仅 " + remaining.size() + " 科）");
            return new CalcResult(null, List.of(), notes);
        }
        List<CalculationStep> bestPicks = remaining.stream().limit(spec.bestN()).toList();
        for (CalculationStep s : bestPicks) {
            used.add(s.subject());
            chosen.add(withRole(s, "best_n"));
        }

        // 5. 处理「最多 2 科加权」（ID=16）：在已选主科目中，仅保留加权增量最大的前 K 科权重 > 1.0
        if (spec.maxWeightedSubjects() != null) {
            int maxK = spec.maxWeightedSubjects();
            List<CalculationStep> weightedOnly = chosen.stream()
                    .filter(s -> s.weight() > 1.0)
                    .sorted(Comparator.comparingDouble((CalculationStep s) -> safeVal(s.weightedScore()) - safeVal(s.convertedScore())).reversed())
                    .toList();
            Set<String> keepWeighted = weightedOnly.stream()
                    .limit(maxK)
                    .map(CalculationStep::subject)
                    .collect(Collectors.toSet());
            chosen = chosen.stream().map(s -> {
                if (s.weight() > 1.0 && !keepWeighted.contains(s.subject())) {
                    return new CalculationStep(s.subject(), s.rawGrade(), s.convertedScore(), 1.0, s.convertedScore(), s.role() + "_weight_capped");
                }
                return s;
            }).collect(Collectors.toList());
        }

        // 5b. 课程级互斥/封顶加权（如 JS1051 仅 1 科理科×2.5 + 1 科×1.5；CUHK 多科仅最佳 1 科或最多 3 科加权）
        chosen = applyProgrammeWeightCaps(prog.getJupasCode(), chosen);

        // 6. 处理第 6 / 第 7 科额外加分（0.2× / 0.5× / PolyU 10% / HKUST 第 6 科%）
        Double bonusRatio = spec.fixedBonusMultiplier();
        if (spec.usesHkust6thBonus()) {
            bonusRatio = config.getHkust6thBonusRatio();
            if (bonusRatio == null) {
                notes.add("缺失：尚未配置 jupas.business.hkust-6th-bonus-ratio（HKUST 第 6 科% 比例）。");
                return new CalcResult(null, chosen, notes);
            }
        }
        if (bonusRatio != null) {
            Optional<CalculationStep> nextBest = pool.stream()
                    .filter(s -> !used.contains(s.subject()))
                    .min(cmp);
            if (nextBest.isPresent()) {
                CalculationStep b = nextBest.get();
                boolean useWeightedForBonus = !spec.usesPolyu6thBonus()
                        || Boolean.TRUE.equals(config.getPolyu6thBonusWeighted());
                double baseForBonus = useWeightedForBonus ? safeVal(b.weightedScore()) : safeVal(b.convertedScore());
                double bonusScore = round4(baseForBonus * bonusRatio);
                String bonusRole = "bonus_" + (chosen.size() + 1) + "th_x" + bonusRatio;
                chosen.add(new CalculationStep(b.subject(), b.rawGrade(), b.convertedScore(), round4(b.weight() * bonusRatio), bonusScore, bonusRole));
            }
        }

        double total = round4(chosen.stream().mapToDouble(s -> safeVal(s.weightedScore())).sum());
        return new CalcResult(total, chosen, notes);
    }

    private Set<String> resolvePool(String slot, String jupasCode, List<String> notes) {
        return switch (slot) {
            case POOL_M1_M2 -> M1_M2_SET;
            case POOL_MATH_ALL -> MATH_ALL_SET;
            case POOL_BIO_CHEM -> BIO_CHEM_SET;
            case POOL_SCI -> {
                if (config.getScienceSubjects().isEmpty()) {
                    notes.add("缺失：尚未配置 jupas.business.science-subjects（Sci 理科科目列表）。");
                    yield null;
                }
                yield new HashSet<>(config.getScienceSubjects());
            }
            case POOL_ELECTIVE -> {
                // 所有非核心科（排除 CHI/ENG/MATH_CP/LS_CSD）
                Set<String> all = new HashSet<>(config.getCategoryASubjects());
                all.removeAll(CORE_SUBJECTS);
                yield all;
            }
            case POOL_DESIGNATED -> {
                List<String> list = config.getDesignatedSubjectsByCode().get(jupasCode);
                if (list == null || list.isEmpty()) {
                    notes.add("缺失：课程 " + jupasCode + " 的指定科 X(S) 清单尚未配置。");
                    yield null;
                }
                yield new HashSet<>(list);
            }
            default -> Set.of(slot);
        };
    }

    public ProgrammeEvalDto evaluateProgramme(StudentScoresRequest input, Programme prog) {
        List<String> notes = new ArrayList<>();
        String methodName = cacheService.getMethodName(prog.getCalculationMethodId())
                .orElseGet(() -> {
                    RuleSpec s = RULE_REGISTRY.get(prog.getCalculationMethodId());
                    return s != null ? s.name() : "Method#" + prog.getCalculationMethodId();
                });

        // 1. 通用基本入学门槛检查（八大/都大标准 332A22 或 332A33：中3、英3、数2、至少2科选修达标）
        ProgrammeWeight weightEntity = cacheService.getWeight(prog.getJupasCode()).orElse(null);
        Boolean eligible = checkBasicEntranceEligibility(prog.getInstitution(), input.grades(), notes);
        if (weightEntity != null && !checkWeightMinRequirements(weightEntity, input.grades(), notes)) {
            eligible = false;
        }

        // 2. 执行 37 种规则引擎运算
        Map<String, Double> scale = loadGradeScale(prog.getInstitution(), prog.getJupasCode());
        Double weightedTotal = null;
        Double maxPossibleScore = null;
        List<CalculationStep> steps = List.of();

        int effectiveMethodId = PROGRAMME_METHOD_OVERRIDES.getOrDefault(prog.getJupasCode(), prog.getCalculationMethodId());
        RuleSpec spec = RULE_REGISTRY.get(effectiveMethodId);
        if (spec == null) {
            notes.add("未知计分方法 ID=" + prog.getCalculationMethodId());
        } else if (scale.isEmpty()) {
            notes.add("缺失：" + prog.getInstitution() + " 的 DSE 等级换算表尚未填入 university_grade_scales。");
        } else if (config.getWeightBeforeBestN() == null) {
            notes.add("缺失：尚未配置 jupas.business.weight-before-best-n（先加权还是先挑科）。");
        } else {
            Map<String, Double> weights = weightEntity != null
                    ? weightEntity.toSubjectWeightMap()
                    : Collections.emptyMap();
            CalcResult calc = evaluateRuleSpec(spec, prog, input.grades(), scale, weights, config.getWeightBeforeBestN());
            weightedTotal = calc.total();
            steps = calc.steps();
            notes.addAll(calc.notes());
            if (weightedTotal == null) {
                eligible = false;
            }
            maxPossibleScore = computeMaxPossibleScore(spec, prog, scale, weights, config.getWeightBeforeBestN());
        }

        // 3. 落差分析状态判定（若历史中位数为 0 但有 average_score 如 HKBU 15 门课，则自动用 average_score 兜底）
        Double median = null;
        if (prog.getMedian() != null && prog.getMedian().doubleValue() > 0) {
            median = prog.getMedian().doubleValue();
        } else if (prog.getAverageScore() != null && prog.getAverageScore().doubleValue() > 0) {
            median = prog.getAverageScore().doubleValue();
            notes.add("参考收分采用院校公布平均分（average_score=" + median + "）。");
        }
        Double lq = null;
        if (prog.getLowerQuartile() != null && prog.getLowerQuartile().doubleValue() > 0) {
            lq = prog.getLowerQuartile().doubleValue();
        }
        Double gapToMedian = (weightedTotal != null && median != null)
                ? round4(weightedTotal - median) : null;

        String gapStatus = "pending_config";
        if (Boolean.FALSE.equals(eligible)) {
            gapStatus = "ineligible";
        } else if (weightedTotal != null && median != null) {
            if (config.getSafeDeltaFromMedian() == null || config.getBorderlineDeltaFromLq() == null) {
                gapStatus = "threshold_not_configured";
            } else if (weightedTotal >= median + config.getSafeDeltaFromMedian()) {
                gapStatus = "safe";
            } else if (lq != null && weightedTotal >= lq - config.getBorderlineDeltaFromLq()) {
                gapStatus = "borderline";
            } else if (lq == null && weightedTotal >= median * 0.94) {
                gapStatus = "borderline";
            } else {
                gapStatus = "below_target";
            }
        }

        DynamicWeightProfile weightProfile = weightingService.computeProfile(input.workPriorityRanks());
        boolean isProf = weightingService.isProfessionalProgramme(prog);
        boolean gradeCompetitive = "safe".equals(gapStatus) || "borderline".equals(gapStatus);
        boolean profBoost = weightProfile.prioritizeProfessionalProgrammes() && isProf && gradeCompetitive;
        Double dseFitScore = computeNormalizedDseFit(weightedTotal, median, lq);
        Double personalityFit = computePersonalityFitScore(input.personalityScores(), prog);
        ProfileMatchService.MatchResult profileMatch = profileMatchService.match(prog.getJupasCode(), input.expectedAttributes());
        Double attributeMatchPct = profileMatch.overallMatchPct();
        Map<String, Double> effectiveDims = input.dimensionScores() != null
                ? new LinkedHashMap<>(input.dimensionScores())
                : new LinkedHashMap<>();
        if (profileMatch.dimensionScores() != null && !profileMatch.dimensionScores().isEmpty()) {
            profileMatch.dimensionScores().forEach(effectiveDims::putIfAbsent);
            if (attributeMatchPct != null) {
                notes.add("問卷屬性接近度：" + Math.round(attributeMatchPct) + "% (樣本數=" + profileMatch.sampleSize() + ")");
            }
        }
        if (personalityFit != null) {
            effectiveDims.putIfAbsent(DynamicWeightingService.DIM_INTEREST_FIELD, personalityFit);
            effectiveDims.putIfAbsent(DynamicWeightingService.DIM_DEPT_FEATURE, personalityFit);
            notes.add("六型人格匹配度：" + Math.round(personalityFit) + "%");
        }
        Double composite = weightingService.computeCompositeScore(
                weightProfile, effectiveDims.isEmpty() ? null : effectiveDims, dseFitScore, isProf && gradeCompetitive, eligible
        );
        if (composite != null) {
            double affinityAdj = computeElectiveAffinityAdjustment(input.grades(), prog, steps);
            if (affinityAdj != 0.0) {
                composite = round4(Math.max(0.0, Math.min(100.0, composite + affinityAdj)));
            }
        }

        Double selectivityPct = null;
        if (median != null && median > 0 && maxPossibleScore != null && maxPossibleScore > 0) {
            if (median > maxPossibleScore * 1.02) {
                notes.add("数据异常：历史中位数(" + median + ")高于当前权重下全5**满分(" + maxPossibleScore + ")，该课程在 jupas_weights 中可能缺少科目权重。");
            } else {
                selectivityPct = computeNormalizedSelectivityPct(median, maxPossibleScore, scale);
            }
        }

        String formulaBreakdown = buildFormulaBreakdown(methodName, steps, weightedTotal);
        String gapLabel = buildGapLabel(gapStatus, gapToMedian);
        ProgrammeEvalDto baseEval = new ProgrammeEvalDto(
                prog.getJupasCode(),
                prog.getInstitution(),
                prog.getNameZh(),
                prog.getNameEn(),
                prog.getCategoryId(),
                prog.getDisciplineType(),
                methodName,
                eligible,
                notes,
                weightedTotal,
                steps,
                formulaBreakdown,
                median,
                lq,
                gapToMedian,
                gapStatus,
                gapLabel,
                profBoost,
                personalityFit,
                attributeMatchPct,
                composite,
                maxPossibleScore,
                selectivityPct,
                null
        );
        if (Boolean.TRUE.equals(input.includeAiAdvice())) {
            String advice = aiAdviceService.generateAdvice(baseEval);
            return new ProgrammeEvalDto(
                    baseEval.jupasCode(), baseEval.institution(), baseEval.nameZh(), baseEval.nameEn(), baseEval.categoryId(),
                    baseEval.disciplineType(), baseEval.calculationMethodName(), baseEval.eligible(), baseEval.notes(),
                    baseEval.weightedTotal(), baseEval.steps(), baseEval.formulaBreakdown(),
                    baseEval.median(), baseEval.lowerQuartile(), baseEval.gapToMedian(),
                    baseEval.gapStatus(), baseEval.gapLabel(), baseEval.professionalBoostApplied(),
                    baseEval.personalityFitPct(), baseEval.attributeMatchPct(),
                    baseEval.compositeRankScore(), baseEval.maxPossibleScore(), baseEval.selectivityPct(), advice
            );
        }
        return baseEval;
    }

    public Map<String, Object> gapAnalysis(StudentScoresRequest req) {
        if (req.targetJupasCodes() == null || req.targetJupasCodes().isEmpty()) {
            return Map.of("count", 0, "results", List.of(), "disclaimer", DISCLAIMER);
        }
        List<Programme> targets = cacheService.getProgrammesByCodes(req.targetJupasCodes());
        List<ProgrammeEvalDto> results = targets.stream().map(p -> evaluateProgramme(req, p)).toList();
        return Map.of("count", results.size(), "results", results, "disclaimer", DISCLAIMER);
    }

    /**
     * Feature B: 「±1分」DSE 成绩动态模拟器（毫秒级全库连锁推算）
     */
    public Map<String, Object> simulate(SimulateRequest req) {
        StudentScoresRequest base = req.baseInput();
        Map<String, String> adjusted = new LinkedHashMap<>(base.grades());
        List<String> changeDesc = new ArrayList<>();
        req.adjustments().forEach((subjRaw, delta) -> {
            String subj = subjRaw.toUpperCase(Locale.ROOT);
            String cur = adjusted.getOrDefault(subj, "U");
            String next = adjustGrade(cur, delta);
            adjusted.put(subj, next);
            if (!cur.equals(next)) {
                changeDesc.add(subj + "由" + cur + (delta > 0 ? "升至" : "降至") + next);
            }
        });
        StudentScoresRequest simInput = new StudentScoresRequest(
                adjusted, base.personalityScores(), base.dimensionScores(),
                base.workPriorityRanks(), base.expectedAttributes(), base.targetJupasCodes(), false
        );

        List<Programme> allProgs = cacheService.getAllProgrammes();
        List<String> newlyEligibleCodes = new ArrayList<>();
        List<String> lostEligibleCodes = new ArrayList<>();
        List<String> upgradedToSafeCodes = new ArrayList<>();
        Map<String, ProgrammeEvalDto> beforeMap = new HashMap<>();
        Map<String, ProgrammeEvalDto> afterMap = new HashMap<>();

        for (Programme p : allProgs) {
            ProgrammeEvalDto before = evaluateProgramme(base, p);
            ProgrammeEvalDto after = evaluateProgramme(simInput, p);
            beforeMap.put(p.getJupasCode(), before);
            afterMap.put(p.getJupasCode(), after);
            if (Boolean.FALSE.equals(before.eligible()) && Boolean.TRUE.equals(after.eligible())) {
                newlyEligibleCodes.add(p.getJupasCode());
            } else if (Boolean.TRUE.equals(before.eligible()) && Boolean.FALSE.equals(after.eligible())) {
                lostEligibleCodes.add(p.getJupasCode());
            }
            if (!"safe".equals(before.gapStatus()) && "safe".equals(after.gapStatus())) {
                upgradedToSafeCodes.add(p.getJupasCode());
            }
        }

        List<String> targetCodes = (base.targetJupasCodes() != null && !base.targetJupasCodes().isEmpty())
                ? base.targetJupasCodes()
                : allProgs.stream().limit(20).map(Programme::getJupasCode).toList();

        List<SimulateDiffDto> diffs = new ArrayList<>();
        for (String code : targetCodes) {
            ProgrammeEvalDto b = beforeMap.get(code.toUpperCase(Locale.ROOT));
            ProgrammeEvalDto a = afterMap.get(code.toUpperCase(Locale.ROOT));
            if (b == null || a == null) continue;
            diffs.add(new SimulateDiffDto(
                    a.jupasCode(), a.nameZh(), b.weightedTotal(), a.weightedTotal(),
                    b.gapStatus(), a.gapStatus(), a.steps(), a.formulaBreakdown()
            ));
        }

        String prefix = changeDesc.isEmpty() ? "成績微調後" : String.join("、", changeDesc) + "後";
        String rippleSummary = prefix + "：" + newlyEligibleCodes.size() + " 個原本不合資格課程即時轉為「合資格」，"
                + upgradedToSafeCodes.size() + " 個課程躍升至「穩陣」。";

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("adjustedGrades", adjusted);
        out.put("newlyEligibleCount", newlyEligibleCodes.size());
        out.put("newlyEligibleCodes", newlyEligibleCodes);
        out.put("lostEligibleCount", lostEligibleCodes.size());
        out.put("upgradedToSafeCount", upgradedToSafeCodes.size());
        out.put("upgradedToSafeCodes", upgradedToSafeCodes);
        out.put("rippleSummary", rippleSummary);
        out.put("diffs", diffs);
        out.put("disclaimer", DISCLAIMER);
        return out;
    }

    private static final Set<String> SCI_ELECTIVES = Set.of("PHY", "CHEM", "BIO", "MATH_M1", "MATH_M2", "ICT", "DAT");
    private static final Set<String> BIZ_ELECTIVES = Set.of("ECON", "BAFS");
    private static final Set<String> ARTS_ELECTIVES = Set.of("HIST", "CHIST", "GEOG", "CLIT", "LITENG", "ERS", "VA", "MUSIC", "THS");

    private static final List<String> PURE_ARTS_KEYWORDS = List.of(
            "中國語言", "中文", "英文", "英語", "日本研究", "韓國", "翻譯", "人類學", "歷史", "哲學", "宗教",
            "藝術", "音樂", "電影", "創意媒體", "文化研究", "新聞", "傳理", "文學士"
    );
    private static final List<String> STEM_MED_KEYWORDS = List.of(
            "理學", "工學", "工程", "醫學", "中醫", "中藥", "護理", "藥劑", "牙醫", "獸醫", "生物", "化學",
            "物理", "數學", "計算機", "電腦", "數據", "人工智能", "科技", "科研", "精算", "復康", "放射", "視光", "測量", "建築"
    );
    private static final List<String> BIZ_KEYWORDS = List.of(
            "工商", "商學", "金融", "會計", "經濟", "市場", "管理", "銀行", "保險", "環球商業", "商業", "酒店", "旅遊"
    );

    /**
     * 選修科-學科領域親和度微調：
     * 純理科選修（如物化生）自動對口加權 STEM/醫療課程，並顯著降權純人文/語言/藝術/區域研究課程，
     * 避免預設推薦被不對口的 Best 5 文科霸榜（同時不影響全合資格清單）。
     */
    private double computeElectiveAffinityAdjustment(Map<String, String> grades, Programme prog, List<CalculationStep> steps) {
        if (grades == null || grades.isEmpty() || prog == null) return 0.0;
        long sciCount = grades.keySet().stream().filter(SCI_ELECTIVES::contains).count();
        long bizCount = grades.keySet().stream().filter(BIZ_ELECTIVES::contains).count();
        long artsCount = grades.keySet().stream().filter(ARTS_ELECTIVES::contains).count();

        String name = (prog.getNameZh() != null ? prog.getNameZh() : "") + " " + (prog.getNameEn() != null ? prog.getNameEn() : "");
        boolean isStemMed = STEM_MED_KEYWORDS.stream().anyMatch(name::contains);
        boolean isBiz = BIZ_KEYWORDS.stream().anyMatch(name::contains);
        boolean isLaw = name.contains("法學") || name.contains("法律");
        boolean isPureArts = !isStemMed && !isBiz && !isLaw && PURE_ARTS_KEYWORDS.stream().anyMatch(name::contains);
        boolean hasWeightedElective = steps != null && steps.stream()
                .anyMatch(s -> !CORE_SUBJECTS.contains(s.subject()) && s.weight() > 1.0);

        if (sciCount >= 2 && artsCount == 0) {
            if (isPureArts) return -24.0;
            if (isStemMed || hasWeightedElective) return 8.0;
        } else if (bizCount >= 2 && sciCount == 0 && artsCount == 0) {
            if (isPureArts) return -15.0;
            if (isBiz || hasWeightedElective) return 8.0;
        } else if (artsCount >= 2 && sciCount == 0 && bizCount == 0) {
            if (isPureArts || hasWeightedElective) return 8.0;
        }
        return 0.0;
    }

    /**
     * 計算學生 JUPAS 六型人格（W/S/C/I/R/E，0~100）與課程人格標籤（0/1）的契合度（0~100）
     */
    private Double computePersonalityFitScore(Map<String, Double> scores, Programme prog) {
        if (scores == null || scores.isEmpty() || prog == null) return null;
        Map<String, Integer> progTraits = new LinkedHashMap<>();
        progTraits.put("W", prog.getPersonalityW());
        progTraits.put("S", prog.getPersonalityS());
        progTraits.put("C", prog.getPersonalityC());
        progTraits.put("I", prog.getPersonalityI());
        progTraits.put("R", prog.getPersonalityR());
        progTraits.put("E", prog.getPersonalityE());

        double matchedSum = 0.0;
        int matchedCount = 0;
        for (Map.Entry<String, Integer> e : progTraits.entrySet()) {
            if (e.getValue() != null && e.getValue() > 0) {
                Double s = scores.get(e.getKey());
                if (s != null) {
                    matchedSum += Math.max(0.0, Math.min(100.0, s));
                    matchedCount++;
                }
            }
        }
        if (matchedCount > 0) {
            return round4(matchedSum / matchedCount);
        }

        // 若資料庫中該課程尚未人工標記 W/S/C/I/R/E 標籤（全為 0 或 NULL），依學科領域與課程名稱推斷預設人格組合
        List<String> inferred = inferDefaultTraits(prog);
        double fbSum = 0.0;
        int fbCount = 0;
        for (String key : inferred) {
            Double s = scores.get(key);
            if (s != null) {
                fbSum += Math.max(0.0, Math.min(100.0, s));
                fbCount++;
            }
        }
        if (fbCount == 0) {
            for (Double s : scores.values()) {
                if (s != null) {
                    fbSum += Math.max(0.0, Math.min(100.0, s));
                    fbCount++;
                }
            }
        }
        return fbCount == 0 ? null : round4(fbSum / fbCount);
    }

    private List<String> inferDefaultTraits(Programme prog) {
        String text = ((prog.getDisciplineType() == null ? "" : prog.getDisciplineType()) + " "
                + (prog.getNameZh() == null ? "" : prog.getNameZh()) + " "
                + (prog.getNameEn() == null ? "" : prog.getNameEn())).toLowerCase(Locale.ROOT);
        if (text.contains("med") || text.contains("nurs") || text.contains("pharm") || text.contains("health") || text.contains("biomed")
                || text.contains("醫") || text.contains("医") || text.contains("藥") || text.contains("药") || text.contains("護") || text.contains("护")) {
            return List.of("I", "S");
        }
        if (text.contains("eng") || text.contains("comput") || text.contains("data") || text.contains("science") || text.contains("math") || text.contains("tech") || text.contains("ai")
                || text.contains("工程") || text.contains("電腦") || text.contains("計算") || text.contains("數據") || text.contains("理學") || text.contains("科技")) {
            return List.of("I", "R");
        }
        if (text.contains("bus") || text.contains("fin") || text.contains("econ") || text.contains("account") || text.contains("manage") || text.contains("market")
                || text.contains("商") || text.contains("金融") || text.contains("經濟") || text.contains("會計") || text.contains("管理")) {
            return List.of("E", "W");
        }
        if (text.contains("law") || text.contains("legal") || text.contains("法學") || text.contains("法律")) {
            return List.of("E", "I");
        }
        if (text.contains("edu") || text.contains("social") || text.contains("psych") || text.contains("counsel")
                || text.contains("教育") || text.contains("社工") || text.contains("社會") || text.contains("心理")) {
            return List.of("S", "C");
        }
        if (text.contains("art") || text.contains("design") || text.contains("media") || text.contains("arch") || text.contains("music") || text.contains("film")
                || text.contains("藝術") || text.contains("設計") || text.contains("傳理") || text.contains("建築") || text.contains("媒體") || text.contains("文")) {
            return List.of("C", "S");
        }
        return List.of("W", "S", "C", "I", "R", "E");
    }

    private Double computeNormalizedDseFit(Double weightedTotal, Double median, Double lq) {
        if (weightedTotal == null) return null;
        Double ref = (median != null && median > 0) ? median : ((lq != null && lq > 0) ? lq : null);
        if (ref == null) return null;

        double ratio = weightedTotal / ref;
        double score;
        if (ratio >= 0.98 && ratio <= 1.08) {
            // 最佳匹配区间（刚好达标至略高于中位数，1.03 为峰值 100 分）
            score = 100.0 - Math.abs(ratio - 1.03) * 120.0;
        } else if (ratio > 1.08 && ratio <= 1.25) {
            // 稳阵偏高（轻微递减，避免高分学生被低分水课霸榜）
            score = 94.0 - (ratio - 1.08) * 60.0;
        } else if (ratio > 1.25) {
            // 明显高分低就
            score = Math.max(60.0, 83.8 - (ratio - 1.25) * 40.0);
        } else if (lq != null && lq > 0 && weightedTotal >= lq) {
            // 介于下四分位与中位数之间（合理冲刺区间）
            double pos = (median != null && median > lq) ? (weightedTotal - lq) / (median - lq) : 0.5;
            score = 78.0 + Math.max(0.0, Math.min(1.0, pos)) * 16.0;
        } else if (ratio >= 0.90) {
            // 略低于下四分位（边缘冲刺）
            score = 65.0 + (ratio - 0.90) * 150.0;
        } else {
            // 明显未达标（大幅降权）
            score = Math.max(0.0, ratio * 60.0);
        }
        return round4(Math.max(0.0, Math.min(100.0, score)));
    }

    private int statusRank(String status) {
        if ("safe".equals(status)) return 3;
        if ("borderline".equals(status)) return 2;
        if ("below_target".equals(status)) return 1;
        return 0;
    }

    private double sweetSpotDistance(ProgrammeEvalDto e) {
        if (e.weightedTotal() == null || e.median() == null || e.median() <= 0) return 999.0;
        return Math.abs(((safeVal(e.weightedTotal()) / Math.max(0.0001, safeVal(e.median())))) - 1.03);
    }

    /**
     * 跨校统一门槛率折算：消除 7 分制（HKBU/LU/EdUHK）与 8.5 分制（HKU/CUHK/HKUST/PolyU/CityU）的非线性失真。
     * 先计算达到该课程中位数所需的平均单科换算分，再通过该校换算表反推等效 DSE 等级（0~7，5=5, 5*=6, 5**=7），
     * 最后统一映射到 0~100%（equivLevel / 7.0 * 100）。
     */
    private Double computeNormalizedSelectivityPct(double median, double maxPossibleScore, Map<String, Double> scale) {
        Double maxGradeScore = scale.get("5**");
        if (maxGradeScore == null || maxGradeScore <= 0) {
            return round4(Math.min(100.0, (median / maxPossibleScore) * 100.0));
        }
        double effectiveWeightSum = maxPossibleScore / maxGradeScore;
        if (effectiveWeightSum <= 0) {
            return round4(Math.min(100.0, (median / maxPossibleScore) * 100.0));
        }
        double neededPerUnit = median / effectiveWeightSum;
        String[] grades = {"U", "1", "2", "3", "4", "5", "5*", "5**"};
        double[] levels = {0.0, 1.0, 2.0, 3.0, 4.0, 5.0, 6.0, 7.0};
        double[] pts = new double[grades.length];
        for (int i = 0; i < grades.length; i++) {
            Double v = scale.get(grades[i]);
            pts[i] = (v != null) ? v : (i == 0 ? 0.0 : pts[i - 1]);
        }
        double equivLevel;
        if (neededPerUnit <= pts[0]) {
            equivLevel = 0.0;
        } else if (neededPerUnit >= pts[pts.length - 1]) {
            equivLevel = 7.0;
        } else {
            equivLevel = 0.0;
            for (int i = 1; i < pts.length; i++) {
                if (neededPerUnit <= pts[i]) {
                    double span = pts[i] - pts[i - 1];
                    double frac = span > 0 ? (neededPerUnit - pts[i - 1]) / span : 0.0;
                    equivLevel = levels[i - 1] + frac * (levels[i] - levels[i - 1]);
                    break;
                }
            }
        }
        return round4(Math.max(0.0, Math.min(100.0, (equivLevel / 7.0) * 100.0)));
    }

    private Double computeMaxPossibleScore(
            RuleSpec spec,
            Programme prog,
            Map<String, Double> scale,
            Map<String, Double> weights,
            boolean weightBeforeBestN
    ) {
        Map<String, String> all5ss = new LinkedHashMap<>();
        for (String s : List.of("CHI", "ENG", "MATH_CP", "MATH_M1", "BIO", "CHEM", "PHY", "ECON", "BAFS", "ICT", "DAT", "HMSC", "HIST", "CHIST", "GEOG", "CLIT", "LITENG", "VA", "MUSIC")) {
            all5ss.put(s, "5**");
        }
        List<String> desig = config.getDesignatedSubjectsByCode().get(prog.getJupasCode());
        if (desig != null) {
            for (String d : desig) all5ss.put(d, "5**");
        }
        return evaluateRuleSpec(spec, prog, all5ss, scale, weights, weightBeforeBestN).total();
    }

    public Map<String, Object> top20(StudentScoresRequest req) {
        return top20(req, "best_fit");
    }

    public Map<String, Object> top20(StudentScoresRequest req, String sortMode) {
        String mode = (sortMode == null || sortMode.isBlank()) ? "best_fit" : sortMode.toLowerCase(Locale.ROOT);
        List<ProgrammeEvalDto> evaluated = cacheService.getAllProgrammes().stream()
                .map(p -> evaluateProgramme(req, p))
                .filter(e -> Boolean.TRUE.equals(e.eligible()))
                .filter(e -> e.weightedTotal() != null && e.median() != null && e.median() > 0 && e.selectivityPct() != null)
                .toList();

        List<ProgrammeEvalDto> realistic = evaluated.stream()
                .filter(e -> "safe".equals(e.gapStatus()) || "borderline".equals(e.gapStatus())
                        || ((safeVal(e.weightedTotal()) / Math.max(0.0001, safeVal(e.median())))) >= 0.85)
                .toList();
        List<ProgrammeEvalDto> pool = realistic.size() >= 10 ? realistic : evaluated;

        // 通用「最好到最坏」排序：严格按跨校统一折算后的录取门槛率从高到低（不叠加专业优先加分，避免低门槛课程反超）
        Comparator<ProgrammeEvalDto> byBestToWorst = Comparator
                .comparingDouble((ProgrammeEvalDto e) -> e.selectivityPct() != null ? e.selectivityPct() : 0.0).reversed()
                .thenComparing(Comparator.comparingInt((ProgrammeEvalDto e) -> statusRank(e.gapStatus())).reversed())
                .thenComparingDouble(this::sweetSpotDistance);

        Comparator<ProgrammeEvalDto> byFit = Comparator
                .comparingDouble((ProgrammeEvalDto e) -> e.compositeRankScore() != null ? e.compositeRankScore() : -1.0).reversed()
                .thenComparingDouble(this::sweetSpotDistance)
                .thenComparing(byBestToWorst);

        List<ProgrammeEvalDto> all;
        switch (mode) {
            case "best_fit" -> {
                // 精准匹配（冲稳保）：约 6 冲 + 8 稳 + 6 保，每档内部均按综合匹配度（含六型人格与 11 维佔重）排序
                List<ProgrammeEvalDto> chong = evaluated.stream()
                        .filter(e -> "borderline".equals(e.gapStatus()))
                        .sorted(byFit)
                        .limit(6)
                        .toList();
                List<ProgrammeEvalDto> safeAll = evaluated.stream()
                        .filter(e -> "safe".equals(e.gapStatus()))
                        .toList();
                List<ProgrammeEvalDto> wen = safeAll.stream()
                        .filter(e -> {
                            double r = safeVal(e.weightedTotal()) / Math.max(0.0001, safeVal(e.median()));
                            return r <= 1.12;
                        })
                        .sorted(byFit)
                        .limit(8)
                        .toList();
                Set<String> picked = new LinkedHashSet<>();
                List<ProgrammeEvalDto> merged = new ArrayList<>();
                for (ProgrammeEvalDto e : chong) {
                    if (picked.add(e.jupasCode())) merged.add(e);
                }
                for (ProgrammeEvalDto e : wen) {
                    if (picked.add(e.jupasCode())) merged.add(e);
                }
                List<ProgrammeEvalDto> bao = safeAll.stream()
                        .filter(e -> !picked.contains(e.jupasCode()))
                        .sorted(byFit)
                        .limit(Math.max(0, 20 - merged.size()))
                        .toList();
                for (ProgrammeEvalDto e : bao) {
                    if (picked.add(e.jupasCode())) merged.add(e);
                }
                if (merged.size() < 20) {
                    pool.stream()
                            .filter(e -> !picked.contains(e.jupasCode()))
                            .sorted(byFit)
                            .limit(20 - merged.size())
                            .forEach(e -> {
                                if (picked.add(e.jupasCode())) merged.add(e);
                            });
                }
                all = merged;
            }
            case "safe_first" -> {
                // 稳阵保底优先（稳阵最好到最坏）：仅取稳阵课程，按门槛率从高到低排
                all = evaluated.stream()
                        .filter(e -> "safe".equals(e.gapStatus()))
                        .sorted(byBestToWorst)
                        .limit(20)
                        .toList();
            }
            case "stretch" -> {
                // 冲刺博一博（边缘冲刺最好到最坏）：优先全部边缘冲刺按门槛率从高到低排，不足 20 用高接近度冲刺课补齐
                List<ProgrammeEvalDto> borderline = evaluated.stream()
                        .filter(e -> "borderline".equals(e.gapStatus()))
                        .sorted(byBestToWorst)
                        .limit(20)
                        .toList();
                if (borderline.size() >= 20) {
                    all = borderline;
                } else {
                    Set<String> picked = borderline.stream().map(ProgrammeEvalDto::jupasCode).collect(Collectors.toSet());
                    List<ProgrammeEvalDto> merged = new ArrayList<>(borderline);
                    evaluated.stream()
                            .filter(e -> "below_target".equals(e.gapStatus()))
                            .filter(e -> !picked.contains(e.jupasCode()))
                            .filter(e -> (safeVal(e.weightedTotal()) / Math.max(0.0001, safeVal(e.median()))) >= 0.88)
                            .sorted(byBestToWorst)
                            .limit(20 - merged.size())
                            .forEach(merged::add);
                    all = merged;
                }
            }
            default -> {
                // "selectivity": 高门槛优先（最好到最坏）
                all = pool.stream()
                        .sorted(byBestToWorst)
                        .limit(20)
                        .toList();
            }
        }

        DynamicWeightProfile profile = weightingService.computeProfile(req.workPriorityRanks());
        return Map.of("sortMode", mode, "weightProfile", profile, "top20", all, "disclaimer", DISCLAIMER);
    }

    private int gradeRank(String g) {
        if (g == null) return -1;
        return DSE_GRADE_ORDER.indexOf(g.trim());
    }

    private Boolean checkBasicEntranceEligibility(String institution, Map<String, String> grades, List<String> notes) {
        if (grades == null || grades.isEmpty()) return false;
        boolean ok = true;
        if (!grades.containsKey("CHI") || gradeRank(grades.get("CHI")) < gradeRank("3")) {
            notes.add("未达基本门槛：中国语文需达 Level 3");
            ok = false;
        }
        if (!grades.containsKey("ENG") || gradeRank(grades.get("ENG")) < gradeRank("3")) {
            notes.add("未达基本门槛：英国语文需达 Level 3");
            ok = false;
        }
        if (!grades.containsKey("MATH_CP") || gradeRank(grades.get("MATH_CP")) < gradeRank("2")) {
            notes.add("未达基本门槛：数学需达 Level 2");
            ok = false;
        }
        // HKU/CUHK/HKUST/PolyU/CityU/HKBU/LU 普遍要求两科选修达 Level 3（其余如 EdUHK/HKMU 为 Level 2）
        boolean reqElective3 = Set.of("HKU", "CUHK", "HKUST", "PolyU", "CityU", "HKBU", "LU").contains(institution);
        int minElectiveRank = reqElective3 ? gradeRank("3") : gradeRank("2");
        long qualifiedElectives = grades.entrySet().stream()
                .filter(e -> !CORE_SUBJECTS.contains(e.getKey()))
                .filter(e -> gradeRank(e.getValue()) >= minElectiveRank)
                .count();
        if (qualifiedElectives < 2) {
            notes.add("未达基本门槛：需至少 2 科选修达 Level " + (reqElective3 ? "3" : "2"));
            ok = false;
        }
        return ok;
    }

    /**
     * Feature D: 全合资格学科动态检索清单（支持按大学、学科范畴、人格/属性/门槛率排序，并过滤严重不达标课程）
     */
    public Map<String, Object> eligibleDirectory(EligibleFilterRequest req) {
        boolean hideFarBelow = req.hideFarBelow() == null || Boolean.TRUE.equals(req.hideFarBelow());
        double minRatio = (req.minScoreRatio() != null && req.minScoreRatio() > 0) ? req.minScoreRatio() : 0.85;
        String sort = (req.sortBy() == null || req.sortBy().isBlank()) ? "selectivity" : req.sortBy().toLowerCase(Locale.ROOT);

        List<ProgrammeEvalDto> list = cacheService.getAllProgrammes().stream()
                .filter(p -> req.institution() == null || req.institution().isBlank() || req.institution().equalsIgnoreCase(p.getInstitution()))
                .filter(p -> req.categoryId() == null || req.categoryId().equals(p.getCategoryId()))
                .filter(p -> req.disciplineType() == null || req.disciplineType().isBlank() || req.disciplineType().equalsIgnoreCase(p.getDisciplineType()))
                .map(p -> evaluateProgramme(req.studentInput(), p))
                .filter(e -> Boolean.TRUE.equals(e.eligible()) && e.weightedTotal() != null)
                .filter(e -> {
                    if (!hideFarBelow) return true;
                    if ("safe".equals(e.gapStatus()) || "borderline".equals(e.gapStatus())) return true;
                    if (e.median() == null || e.median() <= 0) return true;
                    return (e.weightedTotal() / e.median()) >= minRatio;
                })
                .collect(Collectors.toList());

        switch (sort) {
            case "personality" -> list.sort(Comparator
                    .comparingDouble((ProgrammeEvalDto e) -> e.personalityFitPct() != null ? e.personalityFitPct() : -1.0).reversed()
                    .thenComparing(Comparator.comparingDouble((ProgrammeEvalDto e) -> e.compositeRankScore() != null ? e.compositeRankScore() : -1.0).reversed()));
            case "attribute" -> list.sort(Comparator
                    .comparingDouble((ProgrammeEvalDto e) -> e.attributeMatchPct() != null ? e.attributeMatchPct() : -1.0).reversed()
                    .thenComparing(Comparator.comparingDouble((ProgrammeEvalDto e) -> e.compositeRankScore() != null ? e.compositeRankScore() : -1.0).reversed()));
            case "best_fit" -> list.sort(Comparator
                    .comparingDouble((ProgrammeEvalDto e) -> e.compositeRankScore() != null ? e.compositeRankScore() : -1.0).reversed());
            case "institution" -> list.sort(Comparator.comparing(ProgrammeEvalDto::institution)
                    .thenComparing(Comparator.comparingDouble((ProgrammeEvalDto e) -> e.selectivityPct() != null ? e.selectivityPct() : -1.0).reversed()));
            default -> list.sort(Comparator
                    .comparingDouble((ProgrammeEvalDto e) -> e.selectivityPct() != null ? e.selectivityPct() : -1.0).reversed());
        }
        return Map.of("count", list.size(), "sortBy", sort, "items", list, "disclaimer", DISCLAIMER);
    }

    private String buildFormulaBreakdown(String methodName, List<CalculationStep> steps, Double weightedTotal) {
        if (steps == null || steps.isEmpty()) return methodName != null ? methodName : "";
        String expr = steps.stream()
                .map(s -> String.format("%s(%s=%.2f×%s=%.2f)",
                        s.subject(), s.rawGrade(),
                        s.convertedScore() != null ? s.convertedScore() : 0.0,
                        formatWeight(s.weight()),
                        s.weightedScore() != null ? s.weightedScore() : 0.0))
                .collect(Collectors.joining(" + "));
        return (methodName != null ? methodName + ": " : "") + expr
                + (weightedTotal != null ? " = " + String.format("%.2f", weightedTotal) : "");
    }

    private String formatWeight(double w) {
        String s = String.format("%.4f", w).replaceAll("0+$", "").replaceAll("\\.$", "");
        return s.isEmpty() ? "0" : s;
    }

    private String buildGapLabel(String gapStatus, Double gapToMedian) {
        if ("ineligible".equals(gapStatus)) return "未符合最低門檻或選修科要求";
        if (gapToMedian == null) return "暫無官方中位數參考";
        if ("safe".equals(gapStatus)) {
            return gapToMedian >= 0
                    ? String.format("已達標（高出中位數 +%.2f 分）", gapToMedian)
                    : String.format("穩陣（距中位數 %.2f 分）", gapToMedian);
        }
        if ("borderline".equals(gapStatus)) {
            return gapToMedian >= 0
                    ? String.format("邊緣/博一博（高出 +%.2f 分）", gapToMedian)
                    : String.format("邊緣/博一博（欠 %.2f 分）", Math.abs(gapToMedian));
        }
        if ("below_target".equals(gapStatus)) {
            return String.format("欠 %.2f 分", Math.abs(gapToMedian));
        }
        return "待配置";
    }

    private List<CalculationStep> applyProgrammeWeightCaps(String jupasCode, List<CalculationStep> chosen) {
        if (jupasCode == null || chosen == null || chosen.isEmpty()) return chosen;
        List<CalculationStep> res = new ArrayList<>(chosen);
        switch (jupasCode) {
            case "JS1051" -> {
                // 选修一：生物/化学/物理 仅最佳 1 科 ×2.5，其余降为 ×1.5
                res = capGroupWeight(res, Set.of("BIO", "CHEM", "PHY"), 1, 1.5);
                // 选修二：其余候选中最多 1 科 ×1.5，多余降为 ×1.0
                res = capGroupWeight(res, Set.of("BIO", "CHEM", "PHY", "GEOG", "MATH_M1", "MATH_M2"), 2, 1.0);
            }
            case "JS4238" -> res = capGroupWeight(res, Set.of("ECON", "CHEM", "PHY", "ICT"), 1, 1.0);
            case "JS4252" -> res = capGroupWeight(res, Set.of("MATH_M1", "MATH_M2", "ECON", "CHEM", "PHY"), 1, 1.0);
            case "JS4361" -> {
                res = capGroupWeight(res, Set.of("CHI", "ENG"), 1, 1.0);
                res = capGroupWeight(res, Set.of("ECON", "PHY", "ICT"), 1, 1.0);
            }
            case "JS4513" -> res = capGroupWeight(res, Set.of("BIO", "CHEM", "PHY"), 1, 1.0);
            case "JS4537" -> res = capGroupWeight(res, Set.of("ECON", "BIO", "CHEM", "HMSC"), 1, 1.0);
            case "JS4601" -> {
                // 英文或数学仅 1 科 ×1.5，且全卷最多 3 科加权
                res = capGroupWeight(res, Set.of("ENG", "MATH_CP"), 1, 1.0);
                res = capTotalWeightedCount(res, 3);
            }
            case "JS4824" -> res = capGroupWeight(res, Set.of("MATH_M1", "MATH_M2", "ECON", "CHEM", "PHY"), 1, 1.0);
            case "JS6107" -> res = capGroupWeight(res, Set.of("BIO", "CHEM"), 1, 1.0);
            default -> {}
        }
        return res;
    }

    private List<CalculationStep> capGroupWeight(List<CalculationStep> steps, Set<String> group, int maxKeep, double fallbackWeight) {
        List<CalculationStep> matching = steps.stream()
                .filter(s -> group.contains(s.subject()) && s.weight() > fallbackWeight)
                .sorted(Comparator.comparingDouble((CalculationStep s) -> safeVal(s.weightedScore()) - safeVal(s.convertedScore()) * fallbackWeight).reversed())
                .toList();
        if (matching.size() <= maxKeep) return steps;
        Set<String> keep = matching.stream().limit(maxKeep).map(CalculationStep::subject).collect(Collectors.toSet());
        return steps.stream().map(s -> {
            if (group.contains(s.subject()) && s.weight() > fallbackWeight && !keep.contains(s.subject())) {
                double newW = Math.min(s.weight(), fallbackWeight);
                return new CalculationStep(s.subject(), s.rawGrade(), s.convertedScore(), newW, round4(safeVal(s.convertedScore()) * newW), s.role() + "_capped");
            }
            return s;
        }).collect(Collectors.toList());
    }

    private List<CalculationStep> capTotalWeightedCount(List<CalculationStep> steps, int maxWeighted) {
        List<CalculationStep> weighted = steps.stream()
                .filter(s -> s.weight() > 1.0)
                .sorted(Comparator.comparingDouble((CalculationStep s) -> safeVal(s.weightedScore()) - safeVal(s.convertedScore())).reversed())
                .toList();
        if (weighted.size() <= maxWeighted) return steps;
        Set<String> keep = weighted.stream().limit(maxWeighted).map(CalculationStep::subject).collect(Collectors.toSet());
        return steps.stream().map(s -> {
            if (s.weight() > 1.0 && !keep.contains(s.subject())) {
                return new CalculationStep(s.subject(), s.rawGrade(), s.convertedScore(), 1.0, s.convertedScore(), s.role() + "_weight_capped");
            }
            return s;
        }).collect(Collectors.toList());
    }

    private CalculationStep withRole(CalculationStep s, String role) {
        return new CalculationStep(s.subject(), s.rawGrade(), s.convertedScore(), s.weight(), s.weightedScore(), role);
    }

    private double safeVal(Double v) {
        return v != null ? v : 0.0;
    }

    private double round4(double v) {
        return Math.round(v * 10000.0) / 10000.0;
    }

    private static final Set<String> CAT_C_SUBJECTS = Set.of("FRENCH", "JAPANESE", "GERMAN", "SPANISH", "HINDI", "URDU");
    private static final java.util.regex.Pattern QUOTED_SUBJ_PATTERN = java.util.regex.Pattern.compile("\"([A-Z0-9_]+)\"");
    private static final java.util.regex.Pattern LOW_LEVEL_PATTERN = java.util.regex.Pattern.compile("low=(\\d+)");
    private static final java.util.regex.Pattern IF_MATH_PATTERN = java.util.regex.Pattern.compile("if\\s+MATH_CP=([0-9\\s]+(?:or\\s+[0-9\\s]+)*)");

    /**
     * 基于结构化门槛字段（min_CHI/ENG/MATH_CP/M1_M2/CAT_B/CAT_C 与 elective_1/2/3）
     * 校验单门课程的最低入学与特定选修科要求。
     */
    private boolean checkWeightMinRequirements(ProgrammeWeight w, Map<String, String> grades, List<String> notes) {
        if (w == null || grades == null) return true;
        boolean ok = true;

        if (w.getMinChi() != null && w.getMinChi() > 0) {
            if (gradeRank(grades.get("CHI")) < gradeRank(String.valueOf(w.getMinChi()))) {
                notes.add("未達課程門檻：中國語文需達 Level " + w.getMinChi());
                ok = false;
            }
        }
        if (w.getMinEng() != null && w.getMinEng() > 0) {
            if (gradeRank(grades.get("ENG")) < gradeRank(String.valueOf(w.getMinEng()))) {
                notes.add("未達課程門檻：英國語文需達 Level " + w.getMinEng());
                ok = false;
            }
        }
        if (w.getMinMathCp() != null && w.getMinMathCp() > 0) {
            if (gradeRank(grades.get("MATH_CP")) < gradeRank(String.valueOf(w.getMinMathCp()))) {
                notes.add("未達課程門檻：數學必修需達 Level " + w.getMinMathCp());
                ok = false;
            }
        }
        if (w.getMinM1M2() != null && w.getMinM1M2() > 0) {
            int reqRank = gradeRank(String.valueOf(w.getMinM1M2()));
            boolean hasM1M2 = gradeRank(grades.get("MATH_M1")) >= reqRank || gradeRank(grades.get("MATH_M2")) >= reqRank;
            if (!hasM1M2) {
                notes.add("未達課程門檻：M1 或 M2 需達 Level " + w.getMinM1M2());
                ok = false;
            }
        }

        Set<String> usedElectives = new HashSet<>();
        for (String expr : List.of(
                w.getElective1() != null ? w.getElective1() : "",
                w.getElective2() != null ? w.getElective2() : "",
                w.getElective3() != null ? w.getElective3() : ""
        )) {
            if (expr.isBlank()) continue;
            if (!evaluateElectiveRule(expr, grades, usedElectives, w, notes)) {
                ok = false;
            }
        }
        return ok;
    }

    private boolean evaluateElectiveRule(
            String expr, Map<String, String> grades, Set<String> usedElectives, ProgrammeWeight w, List<String> notes
    ) {
        // 1. 若带条件子句 (if MATH_CP=...)，先判断当前学生 MATH_CP 是否触发该条件
        java.util.regex.Matcher ifm = IF_MATH_PATTERN.matcher(expr);
        if (ifm.find()) {
            String mathGrade = grades.getOrDefault("MATH_CP", "");
            boolean condMatched = false;
            for (String tok : ifm.group(1).split("or")) {
                if (mathGrade.equals(tok.trim())) {
                    condMatched = true;
                    break;
                }
            }
            if (!condMatched) return true;
        }

        // 2. 提取最低等级 low=N（默认 Level 3）
        int lowLevel = 3;
        java.util.regex.Matcher lm = LOW_LEVEL_PATTERN.matcher(expr);
        if (lm.find()) {
            lowLevel = Integer.parseInt(lm.group(1));
        }
        int minRank = gradeRank(String.valueOf(lowLevel));

        // 3. 提取所有允许科目/分组 token
        Set<String> tokens = new LinkedHashSet<>();
        java.util.regex.Matcher sm = QUOTED_SUBJ_PATTERN.matcher(expr);
        while (sm.find()) {
            tokens.add(sm.group(1));
        }
        if (tokens.isEmpty()) return true;

        String bestMatch = null;
        int bestRank = -1;
        for (Map.Entry<String, String> ge : grades.entrySet()) {
            String subj = ge.getKey();
            if (CORE_SUBJECTS.contains(subj) || usedElectives.contains(subj)) continue;
            int r = gradeRank(ge.getValue());
            if (r < minRank) continue;
            if (matchesElectiveToken(subj, tokens, w) && r > bestRank) {
                bestRank = r;
                bestMatch = subj;
            }
        }
        if (bestMatch != null) {
            usedElectives.add(bestMatch);
            return true;
        }
        notes.add("未符合特定選修科要求：" + expr);
        return false;
    }

    private boolean matchesElectiveToken(String subj, Set<String> tokens, ProgrammeWeight w) {
        if (tokens.contains(subj)) return true;
        if (tokens.contains("ANY_ELECTIVE")) return true;
        if (tokens.contains("CAT_A_ELECTIVE") && !CAT_C_SUBJECTS.contains(subj) && !subj.startsWith("APL_")) {
            if (M1_M2_SET.contains(subj) && w.getMinM1M2() != null && w.getMinM1M2() == -1) return false;
            return true;
        }
        if (tokens.contains("CAT_C") && CAT_C_SUBJECTS.contains(subj)) {
            return w.getMinCatC() == null || w.getMinCatC() != -1;
        }
        if ((tokens.contains("CAT_B") || tokens.contains("CAT_B_PE") || tokens.contains("CAT_B_SPECIFIED") || tokens.contains("APL_MLS_DII"))
                && subj.startsWith("APL_")) {
            return w.getMinCatB() == null || w.getMinCatB() != -1;
        }
        return false;
    }
}
