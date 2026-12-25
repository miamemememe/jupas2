package jupas.core;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jupas.data.ProgrammeProfile;
import jupas.data.ProgrammeProfileRepository;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * 多属性专业画像接近度引擎：
 * 将学生问卷/前端填写的预期属性向量（0~10分）与数据库 jupas_programme_profiles 中聚合的
 * 真实在读/毕业生专业属性向量逐项比对，输出各维度匹配分（0~100）及总体接近度。
 */
@Service
public class ProfileMatchService {

    public record MatchResult(
            Map<String, Double> dimensionScores,
            Double overallMatchPct,
            int sampleSize
    ) {}

    private final ProgrammeProfileRepository profileRepo;
    private final ObjectMapper objectMapper;

    public ProfileMatchService(ProgrammeProfileRepository profileRepo, ObjectMapper objectMapper) {
        this.profileRepo = profileRepo;
        this.objectMapper = objectMapper;
    }

    public MatchResult match(String jupasCode, Map<String, Map<String, Double>> expectedAttributes) {
        if (jupasCode == null || expectedAttributes == null || expectedAttributes.isEmpty()) {
            return new MatchResult(Map.of(), null, 0);
        }
        Optional<ProgrammeProfile> opt = profileRepo.findById(jupasCode.toUpperCase(Locale.ROOT));
        if (opt.isEmpty() || opt.get().getAttributesJson() == null) {
            return new MatchResult(Map.of(), null, 0);
        }
        ProgrammeProfile profile = opt.get();
        Map<String, Map<String, Double>> actual;
        try {
            actual = objectMapper.readValue(
                    profile.getAttributesJson(),
                    new TypeReference<Map<String, Map<String, Double>>>() {}
            );
        } catch (Exception e) {
            return new MatchResult(Map.of(), null, profile.getSampleSize() != null ? profile.getSampleSize() : 0);
        }

        Map<String, Double> dimScores = new LinkedHashMap<>();
        double totalCloseness = 0.0;
        int totalPairs = 0;

        for (Map.Entry<String, Map<String, Double>> dimEntry : expectedAttributes.entrySet()) {
            String dim = dimEntry.getKey();
            Map<String, Double> userItems = normalizeAliases(dimEntry.getValue());
            Map<String, Double> progItems = actual.get(dim);
            if (userItems == null || userItems.isEmpty() || progItems == null || progItems.isEmpty()) {
                continue;
            }
            double dimSum = 0.0;
            int dimCount = 0;
            for (Map.Entry<String, Double> item : userItems.entrySet()) {
                Double uVal = item.getValue();
                Double pVal = progItems.get(item.getKey());
                if (uVal != null && pVal != null) {
                    double clampedU = Math.max(0.0, Math.min(10.0, uVal));
                    double clampedP = Math.max(0.0, Math.min(10.0, pVal));
                    double closeness = 100.0 * (1.0 - Math.abs(clampedU - clampedP) / 10.0);
                    dimSum += closeness;
                    dimCount++;
                    totalCloseness += closeness;
                    totalPairs++;
                }
            }
            if (dimCount > 0) {
                dimScores.put(dim, Math.round((dimSum / dimCount) * 100.0) / 100.0);
            }
        }

        Double overall = totalPairs > 0 ? Math.round((totalCloseness / totalPairs) * 100.0) / 100.0 : null;
        return new MatchResult(dimScores, overall, profile.getSampleSize() != null ? profile.getSampleSize() : 0);
    }

    /**
     * 兼容 Master1 原始表头瑕疵：
     * - "第財經金融" -> "財經金融"
     * - "社交繪畫創作" -> 同时映射到 "社交" 与 "繪畫創作"
     */
    private Map<String, Double> normalizeAliases(Map<String, Double> raw) {
        if (raw == null) return null;
        Map<String, Double> out = new LinkedHashMap<>();
        for (Map.Entry<String, Double> e : raw.entrySet()) {
            String k = e.getKey();
            Double v = e.getValue();
            if (k == null || v == null) continue;
            if ("第財經金融".equals(k)) {
                out.putIfAbsent("財經金融", v);
            } else if ("社交繪畫創作".equals(k)) {
                out.putIfAbsent("社交", v);
                out.putIfAbsent("繪畫創作", v);
            } else {
                out.put(k, v);
            }
        }
        return out;
    }
}
