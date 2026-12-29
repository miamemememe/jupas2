package jupas.core;

import jupas.data.CalculationMethod;
import jupas.data.CalculationMethodRepository;
import jupas.data.Programme;
import jupas.data.ProgrammeProfile;
import jupas.data.ProgrammeProfileRepository;
import jupas.data.ProgrammeRepository;
import jupas.data.ProgrammeWeight;
import jupas.data.ProgrammeWeightRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * 静态课程数据内存缓存：
 * 将 jupas_programmes、jupas_weights、jupas_calculation_methods、
 * university_grade_scales、jupas_programme_profiles 一次性加载到内存，
 * 避免推荐/合资格清单/模拟器等接口对云端数据库产生 N+1 循环查询。
 * 后台写入课程、权重、草稿审批或画像后调用 invalidate() 触发按需刷新。
 */
@Service
public class JupasDataCacheService {

    private static final Logger log = LoggerFactory.getLogger(JupasDataCacheService.class);

    public record Snapshot(
            List<Programme> programmes,
            Map<String, Programme> programmesByCode,
            Map<String, ProgrammeWeight> weightsByCode,
            Map<Integer, String> methodNamesById,
            Map<String, Map<String, Double>> gradeScales,
            Map<String, ProgrammeProfile> profilesByCode
    ) {}

    private final ProgrammeRepository programmeRepo;
    private final ProgrammeWeightRepository weightRepo;
    private final CalculationMethodRepository methodRepo;
    private final ProgrammeProfileRepository profileRepo;
    private final JdbcTemplate jdbcTemplate;

    private volatile Snapshot snapshot;

    public JupasDataCacheService(
            ProgrammeRepository programmeRepo,
            ProgrammeWeightRepository weightRepo,
            CalculationMethodRepository methodRepo,
            ProgrammeProfileRepository profileRepo,
            JdbcTemplate jdbcTemplate
    ) {
        this.programmeRepo = programmeRepo;
        this.weightRepo = weightRepo;
        this.methodRepo = methodRepo;
        this.profileRepo = profileRepo;
        this.jdbcTemplate = jdbcTemplate;
    }

    public Snapshot getSnapshot() {
        Snapshot current = this.snapshot;
        if (current != null) {
            return current;
        }
        synchronized (this) {
            if (this.snapshot == null) {
                this.snapshot = loadSnapshot();
            }
            return this.snapshot;
        }
    }

    public void invalidate() {
        synchronized (this) {
            this.snapshot = null;
        }
        log.info("JUPAS static data cache invalidated");
    }

    public List<Programme> getAllProgrammes() {
        return getSnapshot().programmes();
    }

    public List<Programme> getProgrammesByCodes(Collection<String> codes) {
        if (codes == null || codes.isEmpty()) {
            return List.of();
        }
        Map<String, Programme> byCode = getSnapshot().programmesByCode();
        List<Programme> out = new ArrayList<>(codes.size());
        for (String raw : codes) {
            if (raw == null) continue;
            Programme p = byCode.get(raw.trim().toUpperCase(Locale.ROOT));
            if (p != null) {
                out.add(p);
            }
        }
        return out;
    }

    public Optional<Programme> getProgramme(String jupasCode) {
        if (jupasCode == null) return Optional.empty();
        return Optional.ofNullable(getSnapshot().programmesByCode().get(jupasCode.trim().toUpperCase(Locale.ROOT)));
    }

    public Optional<ProgrammeWeight> getWeight(String jupasCode) {
        if (jupasCode == null) return Optional.empty();
        return Optional.ofNullable(getSnapshot().weightsByCode().get(jupasCode.trim().toUpperCase(Locale.ROOT)));
    }

    public Optional<String> getMethodName(Integer methodId) {
        if (methodId == null) return Optional.empty();
        return Optional.ofNullable(getSnapshot().methodNamesById().get(methodId));
    }

    public Map<String, Double> getGradeScale(String institution, String jupasCode) {
        if (institution == null) return Map.of();
        String code = (jupasCode == null) ? "" : jupasCode;
        Map<String, Map<String, Double>> scales = getSnapshot().gradeScales();
        Map<String, Double> exact = scales.get(institution + "|" + code);
        if (exact != null && !exact.isEmpty()) {
            return exact;
        }
        if (!code.isEmpty()) {
            Map<String, Double> fallback = scales.get(institution + "|");
            if (fallback != null && !fallback.isEmpty()) {
                return fallback;
            }
        }
        return Map.of();
    }

    public Optional<ProgrammeProfile> getProfile(String jupasCode) {
        if (jupasCode == null) return Optional.empty();
        return Optional.ofNullable(getSnapshot().profilesByCode().get(jupasCode.trim().toUpperCase(Locale.ROOT)));
    }

    private Snapshot loadSnapshot() {
        long startMs = System.currentTimeMillis();

        List<Programme> programmes = Collections.unmodifiableList(new ArrayList<>(programmeRepo.findAll()));
        Map<String, Programme> programmesByCode = new HashMap<>(programmes.size() * 2);
        for (Programme p : programmes) {
            if (p.getJupasCode() != null) {
                programmesByCode.put(p.getJupasCode().trim().toUpperCase(Locale.ROOT), p);
            }
        }

        List<ProgrammeWeight> weightList = weightRepo.findAll();
        Map<String, ProgrammeWeight> weightsByCode = new HashMap<>(weightList.size() * 2);
        for (ProgrammeWeight w : weightList) {
            if (w.getJupasCode() != null) {
                weightsByCode.put(w.getJupasCode().trim().toUpperCase(Locale.ROOT), w);
            }
        }

        List<CalculationMethod> methodList = methodRepo.findAll();
        Map<Integer, String> methodNamesById = new HashMap<>(methodList.size() * 2);
        for (CalculationMethod m : methodList) {
            if (m.getCalculationMethodId() != null && m.getName() != null) {
                methodNamesById.put(m.getCalculationMethodId(), m.getName());
            }
        }

        Map<String, Map<String, Double>> gradeScales = new HashMap<>();
        List<Map<String, Object>> scaleRows = jdbcTemplate.queryForList(
                "SELECT institution, jupas_code, dse_grade, converted_score FROM university_grade_scales"
        );
        for (Map<String, Object> r : scaleRows) {
            Object instObj = r.get("institution");
            Object codeObj = r.get("jupas_code");
            Object gradeObj = r.get("dse_grade");
            Object scoreObj = r.get("converted_score");
            if (instObj == null || gradeObj == null || !(scoreObj instanceof Number n)) {
                continue;
            }
            String key = instObj.toString() + "|" + (codeObj == null ? "" : codeObj.toString());
            gradeScales.computeIfAbsent(key, k -> new HashMap<>())
                    .put(gradeObj.toString(), n.doubleValue());
        }
        Map<String, Map<String, Double>> immutableScales = new HashMap<>(gradeScales.size() * 2);
        for (Map.Entry<String, Map<String, Double>> e : gradeScales.entrySet()) {
            immutableScales.put(e.getKey(), Collections.unmodifiableMap(e.getValue()));
        }

        List<ProgrammeProfile> profileList = profileRepo.findAll();
        Map<String, ProgrammeProfile> profilesByCode = new HashMap<>(profileList.size() * 2);
        for (ProgrammeProfile prof : profileList) {
            if (prof.getJupasCode() != null) {
                profilesByCode.put(prof.getJupasCode().trim().toUpperCase(Locale.ROOT), prof);
            }
        }

        long costMs = System.currentTimeMillis() - startMs;
        log.info("Loaded JUPAS static cache in {} ms: programmes={}, weights={}, methods={}, gradeScales={}, profiles={}",
                costMs, programmes.size(), weightsByCode.size(), methodNamesById.size(), immutableScales.size(), profilesByCode.size());

        return new Snapshot(
                programmes,
                Collections.unmodifiableMap(programmesByCode),
                Collections.unmodifiableMap(weightsByCode),
                Collections.unmodifiableMap(methodNamesById),
                Collections.unmodifiableMap(immutableScales),
                Collections.unmodifiableMap(profilesByCode)
        );
    }
}
