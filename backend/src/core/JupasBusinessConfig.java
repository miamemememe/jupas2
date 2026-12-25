package jupas.core;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Configuration
@ConfigurationProperties(prefix = "jupas.business")
public class JupasBusinessConfig {

    private Boolean weightBeforeBestN;
    private Double hkust6thBonusRatio;
    private Boolean polyu6thBonusWeighted;
    private Double safeDeltaFromMedian;
    private Double borderlineDeltaFromLq;
    private boolean apiKeyAuthEnabled = true;
    private String rateLimitStore = "memory";
    private int sessionTtlHours = 168;
    private List<String> allowedOrigins = new ArrayList<>(List.of("http://localhost:5173", "http://127.0.0.1:5173"));
    private List<String> trustedProxies = new ArrayList<>(List.of("127.0.0.1", "::1", "0:0:0:0:0:0:0:1"));
    private String ragEndpoint = "";
    private String ragApiKey = "";

    private List<String> scienceSubjects = new ArrayList<>();
    private List<String> categoryASubjects = new ArrayList<>();
    private List<String> professionalProgrammeKeywords = new ArrayList<>();
    private Map<String, List<String>> designatedSubjectsByCode = new HashMap<>();

    public Boolean getWeightBeforeBestN() { return weightBeforeBestN; }
    public void setWeightBeforeBestN(Boolean weightBeforeBestN) { this.weightBeforeBestN = weightBeforeBestN; }
    public Double getHkust6thBonusRatio() { return hkust6thBonusRatio; }
    public void setHkust6thBonusRatio(Double hkust6thBonusRatio) { this.hkust6thBonusRatio = hkust6thBonusRatio; }
    public Boolean getPolyu6thBonusWeighted() { return polyu6thBonusWeighted; }
    public void setPolyu6thBonusWeighted(Boolean polyu6thBonusWeighted) { this.polyu6thBonusWeighted = polyu6thBonusWeighted; }
    public Double getSafeDeltaFromMedian() { return safeDeltaFromMedian; }
    public void setSafeDeltaFromMedian(Double safeDeltaFromMedian) { this.safeDeltaFromMedian = safeDeltaFromMedian; }
    public Double getBorderlineDeltaFromLq() { return borderlineDeltaFromLq; }
    public void setBorderlineDeltaFromLq(Double borderlineDeltaFromLq) { this.borderlineDeltaFromLq = borderlineDeltaFromLq; }
    public boolean isApiKeyAuthEnabled() { return apiKeyAuthEnabled; }
    public void setApiKeyAuthEnabled(boolean apiKeyAuthEnabled) { this.apiKeyAuthEnabled = apiKeyAuthEnabled; }
    public String getRagEndpoint() { return ragEndpoint; }
    public void setRagEndpoint(String ragEndpoint) { this.ragEndpoint = ragEndpoint; }
    public String getRagApiKey() { return ragApiKey; }
    public void setRagApiKey(String ragApiKey) { this.ragApiKey = ragApiKey; }
    public List<String> getScienceSubjects() { return scienceSubjects; }
    public void setScienceSubjects(List<String> scienceSubjects) { this.scienceSubjects = scienceSubjects; }
    public List<String> getCategoryASubjects() { return categoryASubjects; }
    public void setCategoryASubjects(List<String> categoryASubjects) { this.categoryASubjects = categoryASubjects; }
    public List<String> getProfessionalProgrammeKeywords() { return professionalProgrammeKeywords; }
    public void setProfessionalProgrammeKeywords(List<String> professionalProgrammeKeywords) {
        this.professionalProgrammeKeywords = professionalProgrammeKeywords;
    }
    public Map<String, List<String>> getDesignatedSubjectsByCode() { return designatedSubjectsByCode; }
    public void setDesignatedSubjectsByCode(Map<String, List<String>> designatedSubjectsByCode) {
        this.designatedSubjectsByCode = designatedSubjectsByCode;
    }

    private String llmBaseUrl;
    private String llmApiKey = "";
    private String llmModelName;
    private List<String> llmApiKeys = new ArrayList<>();

    public String getLlmBaseUrl() { return llmBaseUrl; }
    public void setLlmBaseUrl(String llmBaseUrl) { this.llmBaseUrl = llmBaseUrl; }
    public String getLlmApiKey() { return llmApiKey; }
    public void setLlmApiKey(String llmApiKey) { this.llmApiKey = llmApiKey; }
    public String getLlmModelName() { return llmModelName; }
    public void setLlmModelName(String llmModelName) { this.llmModelName = llmModelName; }
    public List<String> getLlmApiKeys() { return llmApiKeys; }
    public void setLlmApiKeys(List<String> llmApiKeys) { this.llmApiKeys = llmApiKeys; }

    public String getRateLimitStore() { return rateLimitStore; }
    public void setRateLimitStore(String rateLimitStore) { this.rateLimitStore = rateLimitStore; }
    public int getSessionTtlHours() { return sessionTtlHours; }
    public void setSessionTtlHours(int sessionTtlHours) { this.sessionTtlHours = sessionTtlHours; }
    public List<String> getAllowedOrigins() { return allowedOrigins; }
    public void setAllowedOrigins(List<String> allowedOrigins) { this.allowedOrigins = allowedOrigins; }
    public List<String> getTrustedProxies() { return trustedProxies; }
    public void setTrustedProxies(List<String> trustedProxies) { this.trustedProxies = trustedProxies; }
}
