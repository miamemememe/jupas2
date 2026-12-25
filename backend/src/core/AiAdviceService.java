package jupas.core;

import com.fasterxml.jackson.databind.JsonNode;
import jupas.core.JupasBusinessConfig;
import jupas.api.JupasDtos.AiChatMessage;
import jupas.api.JupasDtos.CalculationStep;
import jupas.api.JupasDtos.ProgrammeEvalDto;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 追分建议与多轮追问服务：
 * - 优先调用独立 RAG 端点；未配置或异常时自动走 OpenAI 兼容 LLM（支持多 Key 故障切换）。
 * - 超时时间提升至 60s，避免 LLM 生成较慢时触发超时。
 */
@Service
public class AiAdviceService {

    private final JupasBusinessConfig config;
    private final RestTemplate restTemplate;

    public AiAdviceService(JupasBusinessConfig config) {
        this.config = config;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(10000);
        factory.setReadTimeout(60000);
        this.restTemplate = new RestTemplate(factory);
    }

    public String generateAdvice(ProgrammeEvalDto eval) {
        String systemPrompt = buildSystemContext(eval);
        String userPrompt = "请用简洁中文（150字以内）给出针对这门课程最具体的追分科目建议与 Band A/B 排位策略。";
        return askModel(systemPrompt, List.of(), userPrompt);
    }

    public String chatFollowUp(ProgrammeEvalDto eval, List<AiChatMessage> history, String question) {
        String systemPrompt = buildSystemContext(eval);
        return askModel(systemPrompt, history != null ? history : List.of(), question);
    }

    private String buildSystemContext(ProgrammeEvalDto eval) {
        String stepDetail = (eval.steps() == null || eval.steps().isEmpty())
                ? "暂无明细"
                : eval.steps().stream()
                .map(s -> String.format("%s(%s=%s×%s=%s)", s.subject(), s.rawGrade(), s.convertedScore(), s.weight(), s.weightedScore()))
                .collect(Collectors.joining(", "));
        return String.format(
                "你是专业的香港 JUPAS 升学顾问（RightPick AI）。请严格基于以下已算出的真实数据回答，不要编造分数或公式：\n" +
                "- 目标课程：%s %s (%s)\n" +
                "- 计分公式：%s\n" +
                "- 当前加权总分：%s（历年中位数：%s，下四分位：%s，与中位数落差：%s，状态：%s）\n" +
                "- 计入科目明细：%s\n" +
                "回答要求：简洁、客观、直接给可执行策略，支持用户连续追问。",
                eval.institution(), eval.nameZh(), eval.jupasCode(),
                eval.calculationMethodName(),
                eval.weightedTotal(), eval.median(), eval.lowerQuartile(), eval.gapToMedian(), eval.gapStatus(),
                stepDetail
        );
    }

    private String askModel(String systemPrompt, List<AiChatMessage> history, String question) {
        // 1. 若配置了独立 RAG 端点，优先走 RAG
        if (config.getRagEndpoint() != null && !config.getRagEndpoint().isBlank()) {
            String ragAns = callRagEndpoint(systemPrompt, history, question);
            if (ragAns != null) {
                return ragAns;
            }
        }

        // 2. 走 OpenAI 兼容 LLM（LLM API Hub，多 Key 容错）
        List<String> effectiveKeys = resolveLlmKeys();
        if (config.getLlmBaseUrl() == null || config.getLlmBaseUrl().isBlank() || effectiveKeys.isEmpty()) {
            return "尚未配置 LLM_API_KEY（格式 sk-xxxxxxxx）。";
        }
        return callOpenAiCompatibleLlm(systemPrompt, history, question);
    }

    private String callRagEndpoint(String systemPrompt, List<AiChatMessage> history, String question) {
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            if (config.getRagApiKey() != null && !config.getRagApiKey().isBlank()) {
                headers.setBearerAuth(config.getRagApiKey());
            }
            StringBuilder merged = new StringBuilder(systemPrompt).append("\n");
            for (AiChatMessage m : history) {
                merged.append(m.role()).append(": ").append(m.content()).append("\n");
            }
            merged.append("user: ").append(question);
            var req = new HttpEntity<>(Map.of("query", merged.toString()), headers);
            ResponseEntity<JsonNode> resp = restTemplate.postForEntity(config.getRagEndpoint(), req, JsonNode.class);
            if (resp.getStatusCode().is2xxSuccessful() && resp.getBody() != null) {
                JsonNode body = resp.getBody();
                if (body.hasNonNull("answer")) return body.get("answer").asText();
                if (body.hasNonNull("response")) return body.get("response").asText();
            }
        } catch (Exception ignored) {
            // RAG 异常时自动回退到 OpenAI 兼容 LLM
        }
        return null;
    }

    private String callOpenAiCompatibleLlm(String systemPrompt, List<AiChatMessage> history, String question) {
        String base = config.getLlmBaseUrl().replaceAll("/+$", "");
        String url = base.endsWith("/chat/completions") ? base : base + "/chat/completions";

        List<Map<String, String>> messages = new ArrayList<>();
        messages.add(Map.of("role", "system", "content", systemPrompt));
        // 保留最近 10 轮历史，控制上下文长度与响应速度
        int start = Math.max(0, history.size() - 10);
        for (int i = start; i < history.size(); i++) {
            AiChatMessage m = history.get(i);
            if (m != null && m.role() != null && m.content() != null && !m.content().isBlank()) {
                String r = "assistant".equalsIgnoreCase(m.role()) ? "assistant" : "user";
                messages.add(Map.of("role", r, "content", m.content()));
            }
        }
        messages.add(Map.of("role", "user", "content", question));

        Map<String, Object> payload = Map.of(
                "model", config.getLlmModelName(),
                "temperature", 0.4,
                "messages", messages
        );

        String lastError = null;
        for (String apiKey : resolveLlmKeys()) {
            if (apiKey == null || apiKey.isBlank()) continue;
            try {
                HttpHeaders headers = new HttpHeaders();
                headers.setContentType(MediaType.APPLICATION_JSON);
                headers.setBearerAuth(apiKey.trim());

                var req = new HttpEntity<>(payload, headers);
                ResponseEntity<JsonNode> resp = restTemplate.postForEntity(url, req, JsonNode.class);
                if (resp.getStatusCode().is2xxSuccessful() && resp.getBody() != null) {
                    JsonNode content = resp.getBody().path("choices").path(0).path("message").path("content");
                    if (!content.isMissingNode() && !content.isNull()) {
                        return content.asText().trim();
                    }
                }
            } catch (Exception ex) {
                lastError = ex.getMessage();
            }
        }
        return lastError != null ? ("AI 建议暂不可用：" + lastError) : null;
    }

    private List<String> resolveLlmKeys() {
        List<String> keys = new ArrayList<>();
        if (config.getLlmApiKey() != null && !config.getLlmApiKey().isBlank()) {
            keys.add(config.getLlmApiKey().trim());
        }
        if (config.getLlmApiKeys() != null) {
            for (String k : config.getLlmApiKeys()) {
                if (k != null && !k.isBlank() && !keys.contains(k.trim())) {
                    keys.add(k.trim());
                }
            }
        }
        return keys;
    }
}
