package jupas.core;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jupas.api.JupasDtos.DraftReviewRequest;
import jupas.data.Programme;
import jupas.data.ProgrammeDraft;
import jupas.data.ProgrammeDraftRepository;
import jupas.data.ProgrammeRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

/**
 * 草稿审核与事务性回写服务：
 * - APPROVE 时在同一数据库事务中解析 payload_json，原子回写 jupas_programmes（及可选的 jupas_weights）主表，
 *   形成完整的“抓取/录入 -> 审核 -> 生效”商用闭环；
 * - 任何字段非法或写库失败自动回滚事务，避免草稿状态与主表不一致。
 */
@Service
public class DraftReviewService {

    private static final Set<String> ALLOWED_WEIGHT_COLUMNS = Set.of(
            "chi", "eng", "math_cp", "ls_csd", "math_m1", "math_m2",
            "clit", "liteng", "chist", "econ", "ers", "geog", "hist", "ths",
            "bio", "chem", "phy"
    );

    private final ProgrammeDraftRepository draftRepo;
    private final ProgrammeRepository programmeRepo;
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;
    private final JupasDataCacheService cacheService;

    public DraftReviewService(
            ProgrammeDraftRepository draftRepo,
            ProgrammeRepository programmeRepo,
            JdbcTemplate jdbcTemplate,
            ObjectMapper objectMapper,
            JupasDataCacheService cacheService
    ) {
        this.draftRepo = draftRepo;
        this.programmeRepo = programmeRepo;
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
        this.cacheService = cacheService;
    }

    @Transactional
    public Map<String, Object> reviewDraft(Long draftId, DraftReviewRequest req) {
        String action = req.action().trim().toUpperCase(Locale.ROOT);
        if (!"APPROVE".equals(action) && !"REJECT".equals(action)) {
            throw new IllegalArgumentException("action 仅支持 APPROVE 或 REJECT");
        }

        ProgrammeDraft draft = draftRepo.findById(draftId)
                .orElseThrow(() -> new NoSuchElementException("未找到草稿：" + draftId));

        if (!"DRAFT".equalsIgnoreCase(draft.getReviewStatus())) {
            throw new IllegalStateException("该草稿已处理（当前状态：" + draft.getReviewStatus() + "），不可重复审核");
        }

        List<String> updatedFields = new ArrayList<>();
        if ("APPROVE".equals(action)) {
            updatedFields = applyPayloadToMainTables(draft);
            draft.setReviewStatus("APPROVED");
        } else {
            draft.setReviewStatus("REJECTED");
        }

        draft.setReviewer(req.reviewer().trim());
        draft.setReviewedAt(LocalDateTime.now());
        draftRepo.save(draft);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("draftId", draftId);
        result.put("jupasCode", draft.getJupasCode());
        result.put("status", draft.getReviewStatus());
        result.put("reviewer", draft.getReviewer());
        result.put("appliedToMainTable", "APPROVED".equals(draft.getReviewStatus()));
        result.put("updatedFields", updatedFields);
        return result;
    }

    @SuppressWarnings("unchecked")
    private List<String> applyPayloadToMainTables(ProgrammeDraft draft) {
        Map<String, Object> payload;
        try {
            payload = objectMapper.readValue(draft.getPayloadJson(), new TypeReference<Map<String, Object>>() {});
        } catch (Exception e) {
            throw new IllegalArgumentException("草稿 payloadJson 格式非法，无法解析为 JSON 对象：" + e.getMessage());
        }

        String code = draft.getJupasCode().trim().toUpperCase(Locale.ROOT);
        Programme prog = programmeRepo.findByJupasCode(code).orElse(null);
        boolean isNew = (prog == null);
        if (isNew) {
            prog = new Programme();
            Integer maxId = jdbcTemplate.queryForObject("SELECT COALESCE(MAX(programme_id), 2000) FROM jupas_programmes", Integer.class);
            prog.setProgrammeId((maxId != null ? maxId : 2000) + 1);
            prog.setJupasCode(code);
            String inst = asString(payload.get("institution"));
            if (inst == null || inst.isBlank()) {
                throw new IllegalArgumentException("新增课程草稿必须包含 institution 字段");
            }
            prog.setInstitution(inst);
            prog.setNameEn(Optional.ofNullable(asString(payload.get("nameEn"))).orElse(code));
            prog.setNameZh(Optional.ofNullable(asString(payload.get("nameZh"))).orElse(code));
            prog.setCalculationMethodId(Optional.ofNullable(asInt(payload.get("calculationMethodId"))).orElse(1));
        }

        List<String> updated = new ArrayList<>();
        if (isNew) updated.add("CREATED_NEW_PROGRAMME");

        if (payload.containsKey("institution") && asString(payload.get("institution")) != null) {
            prog.setInstitution(asString(payload.get("institution")));
            updated.add("institution");
        }
        if (payload.containsKey("categoryId")) {
            prog.setCategoryId(asInt(payload.get("categoryId")));
            updated.add("categoryId");
        }
        if (payload.containsKey("nameEn") && asString(payload.get("nameEn")) != null) {
            prog.setNameEn(asString(payload.get("nameEn")));
            updated.add("nameEn");
        }
        if (payload.containsKey("nameZh") && asString(payload.get("nameZh")) != null) {
            prog.setNameZh(asString(payload.get("nameZh")));
            updated.add("nameZh");
        }
        if (payload.containsKey("calculationMethodId") && asInt(payload.get("calculationMethodId")) != null) {
            prog.setCalculationMethodId(asInt(payload.get("calculationMethodId")));
            updated.add("calculationMethodId");
        }
        if (payload.containsKey("upperQuartile")) {
            prog.setUpperQuartile(asBigDecimal(payload.get("upperQuartile")));
            updated.add("upperQuartile");
        }
        if (payload.containsKey("median")) {
            prog.setMedian(asBigDecimal(payload.get("median")));
            updated.add("median");
        }
        if (payload.containsKey("lowerQuartile")) {
            prog.setLowerQuartile(asBigDecimal(payload.get("lowerQuartile")));
            updated.add("lowerQuartile");
        }
        if (payload.containsKey("averageScore")) {
            prog.setAverageScore(asBigDecimal(payload.get("averageScore")));
            updated.add("averageScore");
        }
        if (payload.containsKey("remarkEn")) {
            prog.setRemarkEn(asString(payload.get("remarkEn")));
            updated.add("remarkEn");
        }
        if (payload.containsKey("remarkZh")) {
            prog.setRemarkZh(asString(payload.get("remarkZh")));
            updated.add("remarkZh");
        }
        if (payload.containsKey("disciplineType")) {
            prog.setDisciplineType(asString(payload.get("disciplineType")));
            updated.add("disciplineType");
        }
        if (payload.containsKey("personalityW")) { prog.setPersonalityW(asInt(payload.get("personalityW"))); updated.add("personalityW"); }
        if (payload.containsKey("personalityS")) { prog.setPersonalityS(asInt(payload.get("personalityS"))); updated.add("personalityS"); }
        if (payload.containsKey("personalityC")) { prog.setPersonalityC(asInt(payload.get("personalityC"))); updated.add("personalityC"); }
        if (payload.containsKey("personalityI")) { prog.setPersonalityI(asInt(payload.get("personalityI"))); updated.add("personalityI"); }
        if (payload.containsKey("personalityR")) { prog.setPersonalityR(asInt(payload.get("personalityR"))); updated.add("personalityR"); }
        if (payload.containsKey("personalityE")) { prog.setPersonalityE(asInt(payload.get("personalityE"))); updated.add("personalityE"); }

        programmeRepo.save(prog);

        // 若草稿附带 subjectWeights，则同步事务性回写 jupas_weights 表
        Object rawWeights = payload.get("subjectWeights");
        if (rawWeights instanceof Map<?, ?> wMap && !wMap.isEmpty()) {
            jdbcTemplate.update("INSERT IGNORE INTO jupas_weights (jupas_code) VALUES (?)", code);
            for (Map.Entry<?, ?> entry : wMap.entrySet()) {
                if (entry.getKey() == null || entry.getValue() == null) continue;
                String col = entry.getKey().toString().trim().toLowerCase(Locale.ROOT);
                if (ALLOWED_WEIGHT_COLUMNS.contains(col)) {
                    BigDecimal val = asBigDecimal(entry.getValue());
                    if (val != null) {
                        jdbcTemplate.update("UPDATE jupas_weights SET " + col + " = ? WHERE jupas_code = ?", val, code);
                        updated.add("weight." + col);
                    }
                }
            }
        }

        cacheService.invalidate();
        return updated;
    }

    private String asString(Object v) {
        return v == null ? null : v.toString();
    }

    private Integer asInt(Object v) {
        if (v == null) return null;
        if (v instanceof Number n) return n.intValue();
        String s = v.toString().trim();
        return s.isEmpty() ? null : Integer.parseInt(s);
    }

    private BigDecimal asBigDecimal(Object v) {
        if (v == null) return null;
        if (v instanceof BigDecimal bd) return bd;
        if (v instanceof Number n) return BigDecimal.valueOf(n.doubleValue());
        String s = v.toString().trim();
        return s.isEmpty() ? null : new BigDecimal(s);
    }
}
