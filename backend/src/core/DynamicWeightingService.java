package jupas.core;

import jupas.core.JupasBusinessConfig;
import jupas.api.JupasDtos.DynamicWeightProfile;
import jupas.data.Programme;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * 11 维度动态佔重引擎（严格对应 RP-Formula「佔重」工作表 23/6/2021 规则）
 *
 * 基础权重（总和 = 104）：
 *   1. dseScore (DSE成績配合度)           = 14
 *   2. interestField (學科領域配合度)      = 12
 *   3. interestSubject (學科內容配合度)    = 12
 *   4. uniMotivation (讀大學動機配合度)    = 14
 *   5. uniLife (大學生活配合度)            = 14
 *   6. deptFeature (學系特式配合度)        = 14
 *   7. workScope (工作範籌配合度)          = 5
 *   8. workValues (工作價值觀配合度)       = 4
 *   9. workField (工作領域配合度)          = 5
 *  10. workSubject (工作內容配合度)        = 5
 *  11. workFeature (工作特色配合度)        = 5
 */
@Service
public class DynamicWeightingService {

    public static final String DIM_DSE = "dseScore";
    public static final String DIM_INTEREST_FIELD = "interestField";
    public static final String DIM_INTEREST_SUBJECT = "interestSubject";
    public static final String DIM_UNI_MOTIVATION = "uniMotivation";
    public static final String DIM_UNI_LIFE = "uniLife";
    public static final String DIM_DEPT_FEATURE = "deptFeature";
    public static final String DIM_WORK_SCOPE = "workScope";
    public static final String DIM_WORK_VALUES = "workValues";
    public static final String DIM_WORK_FIELD = "workField";
    public static final String DIM_WORK_SUBJECT = "workSubject";
    public static final String DIM_WORK_FEATURE = "workFeature";

    private static final Set<String> PROFESSIONAL_TRIGGERS = Set.of("高薪", "成為專業人士", "成为专业人士");
    private static final Set<String> INTEREST_TRIGGERS = Set.of(
            "準時下班", "准时下班", "前途", "快樂", "快乐",
            "應用過往知識", "应用过往知识", "壓力低", "压力低",
            "工作與生活平衡", "工作与生活平衡"
    );

    private final JupasBusinessConfig config;

    public DynamicWeightingService(JupasBusinessConfig config) {
        this.config = config;
    }

    public DynamicWeightProfile computeProfile(Map<String, Integer> workPriorityRanks) {
        Map<String, Integer> w = new LinkedHashMap<>();
        w.put(DIM_DSE, 14);
        w.put(DIM_INTEREST_FIELD, 12);
        w.put(DIM_INTEREST_SUBJECT, 12);
        w.put(DIM_UNI_MOTIVATION, 14);
        w.put(DIM_UNI_LIFE, 14);
        w.put(DIM_DEPT_FEATURE, 14);
        w.put(DIM_WORK_SCOPE, 5);
        w.put(DIM_WORK_VALUES, 4);
        w.put(DIM_WORK_FIELD, 5);
        w.put(DIM_WORK_SUBJECT, 5);
        w.put(DIM_WORK_FEATURE, 5);

        boolean prioritizeProfessional = false;
        List<String> triggered = new ArrayList<>();

        if (workPriorityRanks != null) {
            for (Map.Entry<String, Integer> e : workPriorityRanks.entrySet()) {
                String elem = e.getKey();
                Integer rank = e.getValue();
                if (elem == null || rank == null) continue;

                // 高薪 / 成為專業人士 排位 1/2/3 -> DSE 14->34, 工作範籌 5->40 + 专业学科优先
                if (PROFESSIONAL_TRIGGERS.contains(elem) && rank >= 1 && rank <= 3) {
                    w.put(DIM_DSE, Math.max(w.get(DIM_DSE), 34));
                    w.put(DIM_WORK_SCOPE, Math.max(w.get(DIM_WORK_SCOPE), 40));
                    prioritizeProfessional = true;
                    triggered.add(elem + "(排位" + rank + "): DSE→34, 工作範籌→40, 專業學科優先");
                }
                // 高薪 排位 4/5/6 -> DSE 14->24, 工作範籌 5->25
                else if (("高薪".equals(elem)) && rank >= 4 && rank <= 6) {
                    w.put(DIM_DSE, Math.max(w.get(DIM_DSE), 24));
                    w.put(DIM_WORK_SCOPE, Math.max(w.get(DIM_WORK_SCOPE), 25));
                    prioritizeProfessional = true;
                    triggered.add("高薪(排位" + rank + "): DSE→24, 工作範籌→25");
                }

                // 準時下班 / 快樂 / 應用過往知識 / 壓力低 / 工作與生活平衡 / 前途 排位 1/2/3 -> 兴趣领域/科目 12->30
                if (INTEREST_TRIGGERS.contains(elem) && rank >= 1 && rank <= 3) {
                    w.put(DIM_INTEREST_FIELD, Math.max(w.get(DIM_INTEREST_FIELD), 30));
                    w.put(DIM_INTEREST_SUBJECT, Math.max(w.get(DIM_INTEREST_SUBJECT), 30));
                    triggered.add(elem + "(排位" + rank + "): 興趣領域→30, 興趣科目→30");
                }
            }
        }

        int total = w.values().stream().mapToInt(Integer::intValue).sum();
        Map<String, Double> pct = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> e : w.entrySet()) {
            pct.put(e.getKey(), Math.round((e.getValue() * 100.0 / total) * 100.0) / 100.0);
        }

        return new DynamicWeightProfile(w, pct, total, prioritizeProfessional, triggered);
    }

    public boolean isProfessionalProgramme(Programme prog) {
        String text = ((prog.getNameEn() != null ? prog.getNameEn() : "") + " "
                + (prog.getNameZh() != null ? prog.getNameZh() : "")).toLowerCase(Locale.ROOT);
        for (String kw : config.getProfessionalProgrammeKeywords()) {
            if (kw != null && !kw.isBlank() && text.contains(kw.toLowerCase(Locale.ROOT))) {
                return true;
            }
        }
        return false;
    }

    public Double computeCompositeScore(
            DynamicWeightProfile profile,
            Map<String, Double> dimensionScores,
            Double dseFitScore,
            boolean isProfessional,
            Boolean eligible
    ) {
        if ((dimensionScores == null || dimensionScores.isEmpty()) && dseFitScore == null) {
            return null;
        }
        double weightedSum = 0.0;
        double usedWeight = 0.0;

        for (Map.Entry<String, Integer> e : profile.rawWeights().entrySet()) {
            String dim = e.getKey();
            int weight = e.getValue();
            Double score = DIM_DSE.equals(dim)
                    ? (dseFitScore != null ? dseFitScore : (dimensionScores != null ? dimensionScores.get(dim) : null))
                    : (dimensionScores != null ? dimensionScores.get(dim) : null);
            if (score != null) {
                weightedSum += score * weight;
                usedWeight += weight;
            }
        }
        if (usedWeight == 0.0) return null;
        double baseComposite = weightedSum / usedWeight;

        // 当用户重视「成為專業人士/高薪」且成绩许可时，对专业对接学科给予置顶加成
        if (profile.prioritizeProfessionalProgrammes() && isProfessional && !Boolean.FALSE.equals(eligible)) {
            baseComposite += 15.0;
        }
        baseComposite = Math.max(0.0, Math.min(100.0, baseComposite));
        return Math.round(baseComposite * 100.0) / 100.0;
    }
}
