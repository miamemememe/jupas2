package jupas.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import jupas.core.JupasBusinessConfig;
import jupas.api.JupasDtos.*;
import jupas.data.CalculationMethod;
import jupas.data.Programme;
import jupas.data.ProgrammeDraft;
import jupas.data.ProgrammeWeight;
import jupas.data.QuestionnaireResponse;
import jupas.data.CalculationMethodRepository;
import jupas.data.ProgrammeDraftRepository;
import jupas.data.ProgrammeProfile;
import jupas.data.ProgrammeProfileRepository;
import jupas.data.ProgrammeRepository;
import jupas.data.ProgrammeWeightRepository;
import jupas.data.QuestionnaireResponseRepository;
import jupas.core.DynamicWeightingService;
import jupas.core.AiAdviceService;
import jupas.core.DraftReviewService;
import jupas.core.JupasDataCacheService;
import jupas.core.JupasOfficialInfoService;
import jupas.core.JupasRuleEngineService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * RightPick JUPAS 核心业务与后台管理 REST 控制器（前缀 /v1）。
 * 提供元数据查询、课程检索、落差分析、动态模拟、Top 20 推荐、合资格清单、AI 顾问、问卷及草稿审批接口。
 */
@RestController
@RequestMapping("/v1")
@Tag(name = "RightPick JUPAS API", description = "JUPAS 算分、推荐、落差分析与数据管理 REST API（v1）")
public class JupasController {

    private final JupasRuleEngineService engineService;
    private final DynamicWeightingService weightingService;
    private final ProgrammeDraftRepository draftRepo;
    private final QuestionnaireResponseRepository questionnaireRepo;
    private final ProgrammeRepository programmeRepo;
    private final ProgrammeProfileRepository profileRepo;
    private final ProgrammeWeightRepository weightRepo;
    private final CalculationMethodRepository methodRepo;
    private final AiAdviceService aiAdviceService;
    private final JupasBusinessConfig config;
    private final DraftReviewService draftReviewService;
    private final ObjectMapper objectMapper;
    private final JupasDataCacheService cacheService;
    private final JupasOfficialInfoService officialInfoService;

    public JupasController(
            JupasRuleEngineService engineService,
            DynamicWeightingService weightingService,
            ProgrammeDraftRepository draftRepo,
            QuestionnaireResponseRepository questionnaireRepo,
            ProgrammeRepository programmeRepo,
            ProgrammeProfileRepository profileRepo,
            ProgrammeWeightRepository weightRepo,
            CalculationMethodRepository methodRepo,
            AiAdviceService aiAdviceService,
            JupasBusinessConfig config,
            DraftReviewService draftReviewService,
            ObjectMapper objectMapper,
            JupasDataCacheService cacheService,
            JupasOfficialInfoService officialInfoService
    ) {
        this.engineService = engineService;
        this.weightingService = weightingService;
        this.draftRepo = draftRepo;
        this.questionnaireRepo = questionnaireRepo;
        this.programmeRepo = programmeRepo;
        this.profileRepo = profileRepo;
        this.weightRepo = weightRepo;
        this.methodRepo = methodRepo;
        this.aiAdviceService = aiAdviceService;
        this.config = config;
        this.draftReviewService = draftReviewService;
        this.objectMapper = objectMapper;
        this.cacheService = cacheService;
        this.officialInfoService = officialInfoService;
    }

    // =========================================================================
    // 1. 基础数据与课程查询（3 个只读 GET 接口，消除前端硬编码）
    // =========================================================================

    @GetMapping("/jupas/meta")
    @Operation(summary = "1. 获取科目、院校与计分法元数据字典")
    public ApiResponse<Map<String, Object>> getMeta() {
        List<Programme> all = programmeRepo.findAll();
        List<String> institutions = all.stream()
                .map(Programme::getInstitution)
                .filter(Objects::nonNull)
                .distinct()
                .sorted()
                .toList();
        List<Map<String, Object>> methods = methodRepo.findAll().stream()
                .sorted(Comparator.comparingInt(CalculationMethod::getCalculationMethodId))
                .map(m -> Map.<String, Object>of("id", m.getCalculationMethodId(), "name", m.getName()))
                .toList();

        List<Map<String, String>> subjects = List.of(
                Map.of("code", "CHI", "name", "中国语文"),
                Map.of("code", "ENG", "name", "英国语文"),
                Map.of("code", "MATH_CP", "name", "数学"),
                Map.of("code", "MATH_M1", "name", "数学 M1"),
                Map.of("code", "MATH_M2", "name", "数学 M2"),
                Map.of("code", "PHY", "name", "物理"),
                Map.of("code", "CHEM", "name", "化学"),
                Map.of("code", "BIO", "name", "生物"),
                Map.of("code", "ECON", "name", "经济"),
                Map.of("code", "BAFS", "name", "企业、会计与财务概论"),
                Map.of("code", "ICT", "name", "资讯及通讯科技"),
                Map.of("code", "GEOG", "name", "地理"),
                Map.of("code", "HIST", "name", "历史"),
                Map.of("code", "CHIST", "name", "中国历史"),
                Map.of("code", "CLIT", "name", "中国文学"),
                Map.of("code", "LITENG", "name", "英语文学"),
                Map.of("code", "ERS", "name", "伦理与宗教"),
                Map.of("code", "THS", "name", "旅游与款待"),
                Map.of("code", "DAT", "name", "设计与应用科技"),
                Map.of("code", "HMSC", "name", "健康管理与社会关怀"),
                Map.of("code", "TL", "name", "科技与生活"),
                Map.of("code", "VA", "name", "视觉艺术"),
                Map.of("code", "MUSIC", "name", "音乐"),
                Map.of("code", "PE", "name", "体育")
        );

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("grades", List.of("5**", "5*", "5", "4", "3", "2", "1", "U"));
        data.put("subjects", subjects);
        data.put("institutions", institutions);
        data.put("calculationMethods", methods);
        data.put("totalProgrammes", all.size());
        return ApiResponse.ok(data);
    }

    @GetMapping("/jupas/programmes")
    @Operation(summary = "2. 检索 JUPAS 课程列表（支持院校、类别、关键词与分页）")
    public ApiResponse<Map<String, Object>> listProgrammes(
            @RequestParam(required = false) String institution,
            @RequestParam(required = false) Integer categoryId,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size
    ) {
        Map<Integer, String> methodMap = methodRepo.findAll().stream()
                .collect(Collectors.toMap(CalculationMethod::getCalculationMethodId, CalculationMethod::getName, (a, b) -> a));

        String kw = (keyword == null || keyword.isBlank()) ? null : keyword.trim().toLowerCase(Locale.ROOT);
        List<ProgrammeSummaryDto> filtered = programmeRepo.findAll().stream()
                .filter(p -> institution == null || institution.isBlank() || institution.equalsIgnoreCase(p.getInstitution()))
                .filter(p -> categoryId == null || categoryId.equals(p.getCategoryId()))
                .filter(p -> kw == null
                        || (p.getJupasCode() != null && p.getJupasCode().toLowerCase(Locale.ROOT).contains(kw))
                        || (p.getNameZh() != null && p.getNameZh().toLowerCase(Locale.ROOT).contains(kw))
                        || (p.getNameEn() != null && p.getNameEn().toLowerCase(Locale.ROOT).contains(kw)))
                .sorted(Comparator.comparing(Programme::getJupasCode))
                .map(p -> new ProgrammeSummaryDto(
                        p.getJupasCode(), p.getInstitution(), p.getNameZh(), p.getNameEn(),
                        p.getCategoryId(), p.getDisciplineType(), p.getCalculationMethodId(),
                        methodMap.getOrDefault(p.getCalculationMethodId(), "Method#" + p.getCalculationMethodId()),
                        p.getMedian(), p.getLowerQuartile(), p.getAverageScore()
                ))
                .toList();

        int safeSize = Math.max(1, Math.min(size, 200));
        int safePage = Math.max(0, page);
        int from = Math.min(safePage * safeSize, filtered.size());
        int to = Math.min(from + safeSize, filtered.size());

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("total", filtered.size());
        data.put("page", safePage);
        data.put("size", safeSize);
        data.put("items", filtered.subList(from, to));
        return ApiResponse.ok(data);
    }

    @GetMapping("/jupas/programmes/{jupasCode}")
    @Operation(summary = "3. 查询单门 JUPAS 课程完整详情与科目权重")
    public ResponseEntity<ApiResponse<ProgrammeDetailDto>> getProgrammeDetail(@PathVariable String jupasCode) {
        return programmeRepo.findByJupasCode(jupasCode.trim().toUpperCase(Locale.ROOT))
                .map(p -> {
                    String methodName = methodRepo.findById(p.getCalculationMethodId())
                            .map(CalculationMethod::getName)
                            .orElse("Method#" + p.getCalculationMethodId());
                    Map<String, Double> weights = weightRepo.findByJupasCode(p.getJupasCode())
                            .map(ProgrammeWeight::toSubjectWeightMap)
                            .orElseGet(Collections::emptyMap);
                    ProgrammeDetailDto detail = new ProgrammeDetailDto(
                            p.getJupasCode(), p.getInstitution(), p.getNameZh(), p.getNameEn(),
                            p.getCategoryId(), p.getDisciplineType(), p.getCalculationMethodId(), methodName,
                            p.getUpperQuartile(), p.getMedian(), p.getLowerQuartile(), p.getAverageScore(),
                            p.getRemarkZh(), p.getRemarkEn(), weights
                    );
                    return ResponseEntity.ok(ApiResponse.ok(detail));
                })
                .orElseGet(() -> ResponseEntity.status(404)
                        .body(ApiResponse.error("PROGRAMME_NOT_FOUND", "未找到课程：" + jupasCode)));
    }

    // =========================================================================
    // 2. 核心确定性算分引擎（5 个毫秒级 POST 接口，彻底剥离 AI 阻塞）
    // =========================================================================

    @PostMapping("/jupas/gap-analysis")
    @Operation(summary = "4. Feature A — 最多 20 门目标课程落差分析（纯规则算分）")
    public ApiResponse<Map<String, Object>> gapAnalysis(@Valid @RequestBody StudentScoresRequest req) {
        // 强制关闭批量算分里的同步 AI 调用，避免页面卡顿与超时
        StudentScoresRequest pureReq = new StudentScoresRequest(req.grades(), req.personalityScores(), req.dimensionScores(), req.workPriorityRanks(), req.expectedAttributes(), req.targetJupasCodes(), false);
        return ApiResponse.ok(engineService.gapAnalysis(pureReq));
    }

    @PostMapping("/jupas/simulate")
    @Operation(summary = "5. Feature B — 成绩微调模拟（对比调分前后变化）")
    public ApiResponse<Map<String, Object>> simulate(@Valid @RequestBody SimulateRequest req) {
        return ApiResponse.ok(engineService.simulate(req));
    }

    @PostMapping("/jupas/weights-preview")
    @Operation(summary = "6. 11 维度动态佔重实时预览")
    public ApiResponse<DynamicWeightProfile> previewWeights(@RequestBody Map<String, Integer> workPriorityRanks) {
        return ApiResponse.ok(weightingService.computeProfile(workPriorityRanks));
    }

    @PostMapping("/jupas/top20")
    @Operation(summary = "7. Feature C — 全库 Top 20 智能推荐（支持 4 种排序策略）")
    public ApiResponse<Map<String, Object>> top20(
            @Valid @RequestBody StudentScoresRequest req,
            @RequestParam(defaultValue = "selectivity") String sortMode
    ) {
        StudentScoresRequest pureReq = new StudentScoresRequest(req.grades(), req.personalityScores(), req.dimensionScores(), req.workPriorityRanks(), req.expectedAttributes(), req.targetJupasCodes(), false);
        return ApiResponse.ok(engineService.top20(pureReq, sortMode));
    }

    @PostMapping("/jupas/eligible")
    @Operation(summary = "8. Feature D — 全库合资格课程清单筛选与排序")
    public ApiResponse<Map<String, Object>> eligible(@Valid @RequestBody EligibleFilterRequest req) {
        return ApiResponse.ok(engineService.eligibleDirectory(req));
    }

    // =========================================================================
    // 3. AI 升学顾问（1 个独立慢接口，统一承接首轮建议与多轮追问）
    // =========================================================================

    @GetMapping("/jupas/programmes/{jupasCode}/official-info")
    @Operation(summary = "8b. 实时抓取 JUPAS 官网课程公开资讯（带内存缓存）")
    public ApiResponse<Map<String, Object>> officialProgrammeInfo(
            @PathVariable String jupasCode,
            @RequestParam(defaultValue = "tc") String lang
    ) {
        return ApiResponse.ok(officialInfoService.fetchOfficialInfo(jupasCode, lang));
    }

    @PostMapping("/jupas/ai-chat")
    @Operation(summary = "9. 单门课程 AI 追分建议与多轮追问（AI 顾问）")
    public ResponseEntity<ApiResponse<Map<String, Object>>> aiChat(@Valid @RequestBody AiChatRequest req) {
        return programmeRepo.findByJupasCode(req.jupasCode().trim().toUpperCase(Locale.ROOT))
                .map(prog -> {
                    StudentScoresRequest evalReq = new StudentScoresRequest(req.grades(), null, null, req.workPriorityRanks(), null, List.of(prog.getJupasCode()), false);
                    ProgrammeEvalDto eval = engineService.evaluateProgramme(evalReq, prog);
                    String answer = (req.history() == null || req.history().isEmpty())
                            && (req.question() == null || req.question().isBlank())
                            ? aiAdviceService.generateAdvice(eval)
                            : aiAdviceService.chatFollowUp(eval, req.history(), req.question());
                    Map<String, Object> data = new LinkedHashMap<>();
                    data.put("jupasCode", prog.getJupasCode());
                    data.put("programmeName", prog.getNameZh() != null ? prog.getNameZh() : prog.getJupasCode());
                    data.put("weightedTotal", eval.weightedTotal());
                    data.put("median", eval.median());
                    data.put("gapStatus", eval.gapStatus());
                    data.put("answer", answer != null ? answer : "暂未获取到 AI 回复。");
                    return ResponseEntity.ok(ApiResponse.ok(data));
                })
                .orElseGet(() -> ResponseEntity.status(404)
                        .body(ApiResponse.error("PROGRAMME_NOT_FOUND", "未找到课程：" + req.jupasCode())));
    }

    // =========================================================================
    // 4. 问卷采集与甲方运维后台（6 个接口，职责清晰不堆叠）
    // =========================================================================

    @PostMapping({"/jupas/questionnaire", "/jupas/questionnaire/submit"})
    @Operation(summary = "10. 提交问卷入库并返回推导画像（不堆叠全库推荐与 AI）")
    public ApiResponse<Map<String, Object>> submitQuestionnaire(@Valid @RequestBody QuestionnaireSubmitRequest req) throws Exception {
        QuestionnaireResponse entity = new QuestionnaireResponse();
        entity.setEmail(req.email());
        entity.setFirstName(req.firstName());
        entity.setLastName(req.lastName());
        entity.setMaskedName(req.maskedName());
        entity.setUniversityName(req.universityName());
        entity.setSidPrefix(req.sidPrefix());
        entity.setProgrammeFullName(req.programmeFullName());
        entity.setJupasCode(req.jupasCode());
        entity.setEntryYear(req.entryYear());
        entity.setYearOfStudy(req.yearOfStudy());
        entity.setSiblingsCount(req.siblingsCount());
        entity.setDseGradesJson(objectMapper.writeValueAsString(req.dseGrades()));
        entity.setPhysicsTopicsJson(req.physicsTopics() != null ? objectMapper.writeValueAsString(req.physicsTopics()) : null);
        entity.setInterestFieldsJson(objectMapper.writeValueAsString(req.interestFields()));
        entity.setInterestSubjectsJson(objectMapper.writeValueAsString(req.interestSubjects()));
        entity.setUniOpinionsJson(req.uniOpinions() != null ? objectMapper.writeValueAsString(req.uniOpinions()) : null);
        entity.setUniLifeGoalsJson(req.uniLifeGoals() != null ? objectMapper.writeValueAsString(req.uniLifeGoals()) : null);
        entity.setDeptOpinionsJson(req.deptOpinions() != null ? objectMapper.writeValueAsString(req.deptOpinions()) : null);
        entity.setWorkPrioritiesJson(objectMapper.writeValueAsString(req.workPriorities()));
        entity.setGraduateSectionJson(req.graduateSection() != null ? objectMapper.writeValueAsString(req.graduateSection()) : null);
        if (req.personalityRatings() != null) {
            entity.setPersonalityW(req.personalityRatings().get("W"));
            entity.setPersonalityS(req.personalityRatings().get("S"));
            entity.setPersonalityC(req.personalityRatings().get("C"));
            entity.setPersonalityI(req.personalityRatings().get("I"));
            entity.setPersonalityR(req.personalityRatings().get("R"));
            entity.setPersonalityE(req.personalityRatings().get("E"));
        }
        QuestionnaireResponse saved = questionnaireRepo.save(entity);

        Map<String, Integer> derivedRanks = new LinkedHashMap<>();
        List<Map.Entry<String, Integer>> sorted = new ArrayList<>(req.workPriorities().entrySet());
        sorted.sort((a, b) -> Integer.compare(b.getValue() == null ? 0 : b.getValue(), a.getValue() == null ? 0 : a.getValue()));
        int rank = 1;
        for (Map.Entry<String, Integer> e : sorted) {
            derivedRanks.put(e.getKey(), rank++);
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("responseId", saved.getId());
        out.put("derivedWorkPriorityRanks", derivedRanks);
        out.put("weightProfile", weightingService.computeProfile(derivedRanks));
        return ApiResponse.ok(out);
    }

    @GetMapping("/jupas/questionnaire")
    @Operation(summary = "11. 查询已提交的问卷样本（仅 ADMIN 可访问，PII 隐私字段自动脱敏）")
    public ApiResponse<Map<String, Object>> listQuestionnaires(
            @RequestParam(required = false) String jupasCode,
            @RequestParam(required = false) String entryYear,
            @RequestParam(required = false) String email
    ) {
        List<Map<String, Object>> items = questionnaireRepo.findAll().stream()
                .filter(q -> jupasCode == null || jupasCode.isBlank() || jupasCode.equalsIgnoreCase(q.getJupasCode()))
                .filter(q -> entryYear == null || entryYear.isBlank() || entryYear.equalsIgnoreCase(q.getEntryYear()))
                .filter(q -> email == null || email.isBlank() || email.equalsIgnoreCase(q.getEmail()))
                .map(q -> {
                    Map<String, Object> dto = new LinkedHashMap<>();
                    dto.put("id", q.getId());
                    dto.put("maskedEmail", maskEmail(q.getEmail()));
                    dto.put("maskedName", q.getMaskedName());
                    dto.put("universityName", q.getUniversityName());
                    dto.put("programmeFullName", q.getProgrammeFullName());
                    dto.put("jupasCode", q.getJupasCode());
                    dto.put("entryYear", q.getEntryYear());
                    dto.put("yearOfStudy", q.getYearOfStudy());
                    dto.put("personalityW", q.getPersonalityW());
                    dto.put("personalityS", q.getPersonalityS());
                    dto.put("personalityC", q.getPersonalityC());
                    dto.put("personalityI", q.getPersonalityI());
                    dto.put("personalityR", q.getPersonalityR());
                    dto.put("personalityE", q.getPersonalityE());
                    return dto;
                })
                .toList();
        return ApiResponse.ok(Map.of("count", items.size(), "items", items));
    }

    private String maskEmail(String email) {
        if (email == null || !email.contains("@")) return "***";
        String[] parts = email.split("@", 2);
        String local = parts[0];
        String prefix = local.length() <= 2 ? local.substring(0, 1) : local.substring(0, 2);
        return prefix + "***@" + parts[1];
    }

    @PostMapping("/admin/drafts")
    @Operation(summary = "12. 提报课程数据变更草稿（AI 抓取或人工录入）")
    public ApiResponse<ProgrammeDraft> createDraft(@Valid @RequestBody DraftCreateRequest req) {
        ProgrammeDraft d = new ProgrammeDraft();
        d.setJupasCode(req.jupasCode().trim().toUpperCase(Locale.ROOT));
        d.setSourceUrl(req.sourceUrl());
        d.setPayloadJson(req.payloadJson());
        d.setDiffSummaryJson(req.diffSummaryJson());
        d.setReviewStatus("DRAFT");
        return ApiResponse.ok(draftRepo.save(d));
    }

    @GetMapping("/admin/drafts")
    @Operation(summary = "13. 查询待审核或已处理草稿列表")
    public ApiResponse<List<ProgrammeDraft>> listDrafts(@RequestParam(defaultValue = "DRAFT") String status) {
        return ApiResponse.ok(draftRepo.findByReviewStatus(status.trim().toUpperCase(Locale.ROOT)));
    }

    @PostMapping("/admin/drafts/{draftId}/review")
    @Operation(summary = "14. 审核草稿（仅 ADMIN；APPROVE 事务性回写主表，REJECT 驳回）")
    public ResponseEntity<ApiResponse<Map<String, Object>>> reviewDraft(
            @PathVariable Long draftId,
            @Valid @RequestBody DraftReviewRequest req
    ) {
        return ResponseEntity.ok(ApiResponse.ok(draftReviewService.reviewDraft(draftId, req)));
    }

    @GetMapping("/health")
    @Operation(summary = "15. 系统健康检查与数据完整性自检（免鉴权）")
    public ApiResponse<Map<String, Object>> health() {
        long progCount = programmeRepo.count();
        long weightCount = weightRepo.count();
        long methodCount = methodRepo.count();
        boolean aiConfigured = (config.getRagEndpoint() != null && !config.getRagEndpoint().isBlank())
                || (config.getLlmApiKey() != null && !config.getLlmApiKey().isBlank())
                || (config.getLlmApiKeys() != null && !config.getLlmApiKeys().isEmpty());

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("status", progCount > 0 && weightCount >= progCount ? "UP" : "DEGRADED");
        data.put("programmesCount", progCount);
        data.put("weightsCount", weightCount);
        data.put("calculationMethodsCount", methodCount);
        data.put("aiServiceConfigured", aiConfigured);
        data.put("apiKeyAuthEnabled", config.isApiKeyAuthEnabled());
        return ApiResponse.ok(data);
    }

    // =========================================================================
    // 5. 专业问卷属性画像一键导入/查询（Admin-Friendly）
    // =========================================================================

    @PostMapping("/admin/profiles/upsert")
    @Operation(summary = "16. 一键批量导入或更新专业多维属性画像（来自问卷聚合结果）")
    public ApiResponse<Map<String, Object>> upsertProfiles(@RequestBody @Valid List<ProfileUpsertItem> items) throws Exception {
        int count = 0;
        for (ProfileUpsertItem item : items) {
            ProgrammeProfile entity = new ProgrammeProfile();
            entity.setJupasCode(item.jupasCode().trim().toUpperCase(Locale.ROOT));
            entity.setSampleSize(item.sampleSize() != null ? item.sampleSize() : 0);
            entity.setGraduateSampleSize(item.graduateSampleSize() != null ? item.graduateSampleSize() : 0);
            entity.setAttributesJson(objectMapper.writeValueAsString(item.attributes()));
            entity.setUpdatedAt(LocalDateTime.now());
            profileRepo.save(entity);
            count++;
        }
        cacheService.invalidate();
        return ApiResponse.ok(Map.of("upsertedCount", count));
    }

    @GetMapping("/admin/profiles/{jupasCode}")
    @Operation(summary = "17. 查询单门课程的聚合问卷属性画像")
    public ApiResponse<Map<String, Object>> getProfile(@PathVariable String jupasCode) throws Exception {
        ProgrammeProfile p = profileRepo.findById(jupasCode.trim().toUpperCase(Locale.ROOT))
                .orElseThrow(() -> new NoSuchElementException("Profile not found: " + jupasCode));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("jupasCode", p.getJupasCode());
        out.put("sampleSize", p.getSampleSize());
        out.put("graduateSampleSize", p.getGraduateSampleSize());
        out.put("attributes", objectMapper.readValue(p.getAttributesJson(), Map.class));
        out.put("updatedAt", p.getUpdatedAt());
        return ApiResponse.ok(out);
    }
}
