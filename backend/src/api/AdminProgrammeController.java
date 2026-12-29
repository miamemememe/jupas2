package jupas.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jupas.api.JupasDtos.ApiResponse;
import jupas.core.JupasDataCacheService;
import jupas.data.CalculationMethod;
import jupas.data.CalculationMethodRepository;
import jupas.data.Programme;
import jupas.data.ProgrammeRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 管理员后台：课程收生要求、计分公式与科目比重结构化管理及一键批量导入/更新接口（仅 ADMIN 可访问）。
 */
@RestController
@RequestMapping("/v1/admin/programmes")
@Tag(name = "RightPick Admin Programme Management API", description = "非技术人员友好的课程最低要求、计分公式与科目比重可视化管理及一键批量导入接口")
public class AdminProgrammeController {

    private static final List<String> WEIGHT_COLS = List.of(
            "chi", "eng", "math_cp", "math_m1", "math_m2",
            "bio", "chem", "phy", "econ", "geog", "hist", "chist",
            "clit", "liteng", "ers", "ths"
    );

    private final ProgrammeRepository programmeRepo;
    private final CalculationMethodRepository methodRepo;
    private final JdbcTemplate jdbcTemplate;
    private final JupasDataCacheService cacheService;

    public AdminProgrammeController(
            ProgrammeRepository programmeRepo,
            CalculationMethodRepository methodRepo,
            JdbcTemplate jdbcTemplate,
            JupasDataCacheService cacheService
    ) {
        this.programmeRepo = programmeRepo;
        this.methodRepo = methodRepo;
        this.jdbcTemplate = jdbcTemplate;
        this.cacheService = cacheService;
    }

    public record ProgrammeUpsertRequest(
            @NotBlank String jupasCode,
            String institution,
            String nameZh,
            String nameEn,
            Integer calculationMethodId,
            BigDecimal upperQuartile,
            BigDecimal median,
            BigDecimal lowerQuartile,
            String disciplineType,
            String remarkZh,
            String remarkEn,
            Integer minChi,
            Integer minEng,
            Integer minMathCp,
            Integer minM1M2,
            String elective1,
            String elective2,
            String elective3,
            Map<String, BigDecimal> weights
    ) {}

    @GetMapping
    @Operation(summary = "查询全库课程结构化配置（含收生要求、计分公式与科目权重）")
    public ApiResponse<Map<String, Object>> listStructuredProgrammes(
            @RequestParam(required = false) String institution,
            @RequestParam(required = false) String keyword
    ) {
        Map<Integer, String> methodMap = methodRepo.findAll().stream()
                .collect(Collectors.toMap(CalculationMethod::getCalculationMethodId, CalculationMethod::getName, (a, b) -> a));

        Map<String, Map<String, Object>> weightByCode = new HashMap<>();
        List<Map<String, Object>> wRows = jdbcTemplate.queryForList(
                "SELECT jupas_code, chi, eng, math_cp, math_m1, math_m2, bio, chem, phy, econ, geog, hist, chist, clit, liteng, ers, ths, " +
                "min_chi, min_eng, min_math_cp, min_m1_m2, elective_1, elective_2, elective_3 FROM jupas_weights"
        );
        for (Map<String, Object> wr : wRows) {
            Object codeObj = wr.get("jupas_code");
            if (codeObj != null) {
                weightByCode.put(codeObj.toString().toUpperCase(Locale.ROOT), wr);
            }
        }

        String kw = (keyword == null || keyword.isBlank()) ? null : keyword.trim().toLowerCase(Locale.ROOT);
        List<Map<String, Object>> items = programmeRepo.findAll().stream()
                .filter(p -> institution == null || institution.isBlank() || institution.equalsIgnoreCase(p.getInstitution()))
                .filter(p -> kw == null
                        || (p.getJupasCode() != null && p.getJupasCode().toLowerCase(Locale.ROOT).contains(kw))
                        || (p.getNameZh() != null && p.getNameZh().toLowerCase(Locale.ROOT).contains(kw))
                        || (p.getNameEn() != null && p.getNameEn().toLowerCase(Locale.ROOT).contains(kw)))
                .sorted(Comparator.comparing(Programme::getJupasCode))
                .map(p -> {
                    String code = p.getJupasCode().toUpperCase(Locale.ROOT);
                    Map<String, Object> wr = weightByCode.getOrDefault(code, Collections.emptyMap());
                    Map<String, Object> weights = new LinkedHashMap<>();
                    for (String col : WEIGHT_COLS) {
                        Object v = wr.get(col);
                        weights.put(col, v != null ? v : BigDecimal.ONE);
                    }
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("jupasCode", p.getJupasCode());
                    item.put("institution", p.getInstitution());
                    item.put("nameZh", p.getNameZh());
                    item.put("nameEn", p.getNameEn());
                    item.put("calculationMethodId", p.getCalculationMethodId());
                    item.put("calculationMethodName", methodMap.getOrDefault(p.getCalculationMethodId(), "Method#" + p.getCalculationMethodId()));
                    item.put("upperQuartile", p.getUpperQuartile());
                    item.put("median", p.getMedian());
                    item.put("lowerQuartile", p.getLowerQuartile());
                    item.put("disciplineType", p.getDisciplineType());
                    item.put("remarkZh", p.getRemarkZh());
                    item.put("remarkEn", p.getRemarkEn());
                    item.put("minChi", toIntOrZero(wr.get("min_chi")));
                    item.put("minEng", toIntOrZero(wr.get("min_eng")));
                    item.put("minMathCp", toIntOrZero(wr.get("min_math_cp")));
                    item.put("minM1M2", toIntOrZero(wr.get("min_m1_m2")));
                    item.put("elective1", wr.get("elective_1"));
                    item.put("elective2", wr.get("elective_2"));
                    item.put("elective3", wr.get("elective_3"));
                    item.put("weights", weights);
                    return item;
                })
                .toList();

        List<Map<String, Object>> methods = methodRepo.findAll().stream()
                .sorted(Comparator.comparingInt(CalculationMethod::getCalculationMethodId))
                .map(m -> Map.<String, Object>of("id", m.getCalculationMethodId(), "name", m.getName()))
                .toList();

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("total", items.size());
        out.put("methods", methods);
        out.put("items", items);
        return ApiResponse.ok(out);
    }

    @PutMapping("/{jupasCode}")
    @Transactional
    @Operation(summary = "单门课程结构化更新（收生要求、计分公式、科目权重立即生效）")
    public ApiResponse<Map<String, Object>> upsertSingle(
            @PathVariable String jupasCode,
            @Valid @RequestBody ProgrammeUpsertRequest req
    ) {
        String code = jupasCode.trim().toUpperCase(Locale.ROOT);
        ProgrammeUpsertRequest normalized = new ProgrammeUpsertRequest(
                code, req.institution(), req.nameZh(), req.nameEn(),
                req.calculationMethodId(), req.upperQuartile(), req.median(), req.lowerQuartile(),
                req.disciplineType(), req.remarkZh(), req.remarkEn(),
                req.minChi(), req.minEng(), req.minMathCp(), req.minM1M2(),
                req.elective1(), req.elective2(), req.elective3(), req.weights()
        );
        boolean created = upsertOne(normalized);
        return ApiResponse.ok(Map.of("jupasCode", code, "created", created, "updated", !created));
    }

    @PostMapping("/bulk-upsert")
    @Transactional
    @Operation(summary = "一键批量导入或更新课程收生要求、计分公式与科目权重（支持 CSV/JSON 转换后提交）")
    public ApiResponse<Map<String, Object>> bulkUpsert(@RequestBody List<ProgrammeUpsertRequest> items) {
        if (items == null || items.isEmpty()) {
            throw new IllegalArgumentException("导入列表不能为空");
        }
        int createdCount = 0;
        int updatedCount = 0;
        List<String> errors = new ArrayList<>();

        for (int i = 0; i < items.size(); i++) {
            ProgrammeUpsertRequest req = items.get(i);
            if (req == null || req.jupasCode() == null || req.jupasCode().isBlank()) {
                errors.add("第 " + (i + 1) + " 行缺少 jupasCode");
                continue;
            }
            if (req.calculationMethodId() != null && (req.calculationMethodId() < 1 || req.calculationMethodId() > 37)) {
                errors.add(req.jupasCode() + ": calculationMethodId 必须在 1~37 之间");
                continue;
            }
            try {
                boolean created = upsertOne(req);
                if (created) createdCount++;
                else updatedCount++;
            } catch (Exception e) {
                errors.add(req.jupasCode() + ": " + e.getMessage());
            }
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("totalSubmitted", items.size());
        out.put("createdCount", createdCount);
        out.put("updatedCount", updatedCount);
        out.put("failedCount", errors.size());
        out.put("errors", errors);
        return ApiResponse.ok(out);
    }

    private boolean upsertOne(ProgrammeUpsertRequest req) {
        String code = req.jupasCode().trim().toUpperCase(Locale.ROOT);
        if (req.calculationMethodId() != null && (req.calculationMethodId() < 1 || req.calculationMethodId() > 37)) {
            throw new IllegalArgumentException("计分公式 ID 必须在原始 1~37 范围内");
        }

        Programme prog = programmeRepo.findByJupasCode(code).orElse(null);
        boolean isNew = (prog == null);
        if (isNew) {
            prog = new Programme();
            Integer maxId = jdbcTemplate.queryForObject("SELECT COALESCE(MAX(programme_id), 2000) FROM jupas_programmes", Integer.class);
            prog.setProgrammeId((maxId != null ? maxId : 2000) + 1);
            prog.setJupasCode(code);
            if (req.institution() == null || req.institution().isBlank()) {
                throw new IllegalArgumentException("新增课程必须提供院校名称 (institution)");
            }
            prog.setInstitution(req.institution().trim());
            prog.setNameEn(req.nameEn() != null && !req.nameEn().isBlank() ? req.nameEn().trim() : code);
            prog.setNameZh(req.nameZh() != null && !req.nameZh().isBlank() ? req.nameZh().trim() : code);
            prog.setCalculationMethodId(req.calculationMethodId() != null ? req.calculationMethodId() : 1);
        } else {
            if (req.institution() != null && !req.institution().isBlank()) prog.setInstitution(req.institution().trim());
            if (req.nameZh() != null && !req.nameZh().isBlank()) prog.setNameZh(req.nameZh().trim());
            if (req.nameEn() != null && !req.nameEn().isBlank()) prog.setNameEn(req.nameEn().trim());
            if (req.calculationMethodId() != null) prog.setCalculationMethodId(req.calculationMethodId());
        }

        if (req.upperQuartile() != null) prog.setUpperQuartile(req.upperQuartile());
        if (req.median() != null) prog.setMedian(req.median());
        if (req.lowerQuartile() != null) prog.setLowerQuartile(req.lowerQuartile());
        if (req.disciplineType() != null) prog.setDisciplineType(req.disciplineType().trim());
        if (req.remarkZh() != null) prog.setRemarkZh(req.remarkZh());
        if (req.remarkEn() != null) prog.setRemarkEn(req.remarkEn());
        programmeRepo.save(prog);

        // 同步更新 jupas_weights（最低要求 + 计分公式 + 各科比重）
        jdbcTemplate.update(
                "INSERT IGNORE INTO jupas_weights (jupas_code, calculation_method_id) VALUES (?, ?)",
                code, prog.getCalculationMethodId()
        );
        jdbcTemplate.update(
                "UPDATE jupas_weights SET calculation_method_id = ?, " +
                "min_chi = COALESCE(?, min_chi), min_eng = COALESCE(?, min_eng), " +
                "min_math_cp = COALESCE(?, min_math_cp), min_m1_m2 = COALESCE(?, min_m1_m2), " +
                "elective_1 = ?, elective_2 = ?, elective_3 = ? WHERE jupas_code = ?",
                prog.getCalculationMethodId(),
                req.minChi(), req.minEng(), req.minMathCp(), req.minM1M2(),
                emptyToNull(req.elective1()), emptyToNull(req.elective2()), emptyToNull(req.elective3()),
                code
        );

        if (req.weights() != null && !req.weights().isEmpty()) {
            for (String col : WEIGHT_COLS) {
                BigDecimal val = req.weights().get(col);
                if (val == null) val = req.weights().get(col.toUpperCase(Locale.ROOT));
                if (val != null) {
                    jdbcTemplate.update("UPDATE jupas_weights SET " + col + " = ? WHERE jupas_code = ?", val, code);
                }
            }
        }
        cacheService.invalidate();
        return isNew;
    }

    private int toIntOrZero(Object v) {
        return v instanceof Number n ? n.intValue() : 0;
    }

    private String emptyToNull(String s) {
        return (s == null || s.isBlank()) ? null : s.trim();
    }
}
