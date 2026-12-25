package jupas.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public class JupasDtos {

    public static final String DISCLAIMER =
            "数据基于历年收生统计，仅供参考，最终收生要求及计分方法以各大学及 JUPAS 官方最新公布为准。";

    public record ApiResponse<T>(
            String code,
            String message,
            T data,
            String disclaimer
    ) {
        public static <T> ApiResponse<T> ok(T data) {
            return new ApiResponse<>("OK", "success", data, DISCLAIMER);
        }

        public static <T> ApiResponse<T> error(String code, String message) {
            return new ApiResponse<>(code, message, null, DISCLAIMER);
        }
    }

    public record ProgrammeSummaryDto(
            String jupasCode,
            String institution,
            String nameZh,
            String nameEn,
            Integer categoryId,
            String disciplineType,
            Integer calculationMethodId,
            String calculationMethodName,
            BigDecimal median,
            BigDecimal lowerQuartile,
            BigDecimal averageScore
    ) {}

    public record ProgrammeDetailDto(
            String jupasCode,
            String institution,
            String nameZh,
            String nameEn,
            Integer categoryId,
            String disciplineType,
            Integer calculationMethodId,
            String calculationMethodName,
            BigDecimal upperQuartile,
            BigDecimal median,
            BigDecimal lowerQuartile,
            BigDecimal averageScore,
            String remarkZh,
            String remarkEn,
            Map<String, Double> subjectWeights
    ) {}

    public record StudentScoresRequest(
            @NotEmpty Map<String, String> grades,
            Map<String, Double> personalityScores,
            Map<String, Double> dimensionScores,
            Map<String, Integer> workPriorityRanks,
            Map<String, Map<String, Double>> expectedAttributes,
            @Size(max = 20) List<String> targetJupasCodes,
            Boolean includeAiAdvice
    ) {}

    public record CalculationStep(
            String subject,
            String rawGrade,
            Double convertedScore,
            double weight,
            Double weightedScore,
            String role
    ) {}

    public record DynamicWeightProfile(
            Map<String, Integer> rawWeights,
            Map<String, Double> normalizedPct,
            int totalWeight,
            boolean prioritizeProfessionalProgrammes,
            List<String> triggeredRules
    ) {}

    public record ProgrammeEvalDto(
            String jupasCode,
            String institution,
            String nameZh,
            String nameEn,
            Integer categoryId,
            String disciplineType,
            String calculationMethodName,
            Boolean eligible,
            List<String> notes,
            Double weightedTotal,
            List<CalculationStep> steps,
            String formulaBreakdown,
            Double median,
            Double lowerQuartile,
            Double gapToMedian,
            String gapStatus,
            String gapLabel,
            Boolean professionalBoostApplied,
            Double personalityFitPct,
            Double attributeMatchPct,
            Double compositeRankScore,
            Double maxPossibleScore,
            Double selectivityPct,
            String aiAdvice
    ) {}

    public record SimulateRequest(
            StudentScoresRequest baseInput,
            @NotEmpty Map<String, Integer> adjustments
    ) {}

    public record SimulateDiffDto(
            String jupasCode,
            String nameZh,
            Double beforeTotal,
            Double afterTotal,
            String beforeStatus,
            String afterStatus,
            List<CalculationStep> afterSteps,
            String afterFormulaBreakdown
    ) {}

    public record EligibleFilterRequest(
            StudentScoresRequest studentInput,
            String institution,
            Integer categoryId,
            String disciplineType,
            Boolean hideFarBelow,
            Double minScoreRatio,
            String sortBy
    ) {}

    public record ProfileUpsertItem(
            @NotBlank String jupasCode,
            Integer sampleSize,
            Integer graduateSampleSize,
            @NotEmpty Map<String, Map<String, Double>> attributes
    ) {}

    public record DraftCreateRequest(
            @NotBlank String jupasCode,
            String sourceUrl,
            @NotBlank String payloadJson,
            String diffSummaryJson
    ) {}

    public record DraftReviewRequest(
            @NotBlank String action,
            @NotBlank String reviewer
    ) {}

    public record QuestionnaireSubmitRequest(
            @NotBlank String email,
            @NotBlank String firstName,
            @NotBlank String lastName,
            @NotBlank String maskedName,
            String universityName,
            String sidPrefix,
            String programmeFullName,
            String jupasCode,
            String entryYear,
            String yearOfStudy,
            String siblingsCount,
            @NotEmpty Map<String, String> dseGrades,
            Map<String, Integer> physicsTopics,
            @NotEmpty Map<String, Integer> interestFields,
            @NotEmpty Map<String, Integer> interestSubjects,
            Map<String, Integer> uniOpinions,
            Map<String, Integer> uniLifeGoals,
            Map<String, Integer> deptOpinions,
            @NotEmpty Map<String, Integer> workPriorities,
            Map<String, Object> graduateSection,
            Map<String, Integer> personalityRatings
    ) {}

    public record AiChatMessage(
            String role,
            String content
    ) {}

    /**
     * 单门课程 AI 追分建议 / 多轮追问请求：
     * - 首轮生成追分建议时，history 与 question 可留空；
     * - 多轮追问时传入 history 与非空 question。
     */
    public record AiChatRequest(
            @NotBlank String jupasCode,
            @NotEmpty Map<String, String> grades,
            Map<String, Integer> workPriorityRanks,
            List<AiChatMessage> history,
            String question
    ) {}
}
