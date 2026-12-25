package jupas.data;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

@Entity
@Table(name = "jupas_weights")
public class ProgrammeWeight {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(name = "jupas_code", nullable = false, unique = true)
    private String jupasCode;

    private BigDecimal chi = BigDecimal.ONE;
    private BigDecimal eng = BigDecimal.ONE;
    @Column(name = "math_cp") private BigDecimal mathCp = BigDecimal.ONE;
    @Column(name = "ls_csd") private BigDecimal lsCsd = BigDecimal.ONE;
    @Column(name = "math_m1") private BigDecimal mathM1 = BigDecimal.ONE;
    @Column(name = "math_m2") private BigDecimal mathM2 = BigDecimal.ONE;
    private BigDecimal clit = BigDecimal.ONE;
    private BigDecimal liteng = BigDecimal.ONE;
    private BigDecimal chist = BigDecimal.ONE;
    private BigDecimal econ = BigDecimal.ONE;
    private BigDecimal ers = BigDecimal.ONE;
    private BigDecimal geog = BigDecimal.ONE;
    private BigDecimal hist = BigDecimal.ONE;
    private BigDecimal ths = BigDecimal.ONE;
    private BigDecimal bio = BigDecimal.ONE;
    private BigDecimal chem = BigDecimal.ONE;
    private BigDecimal phy = BigDecimal.ONE;

    public String getJupasCode() { return jupasCode; }

    public Map<String, Double> toSubjectWeightMap() {
        Map<String, Double> map = new LinkedHashMap<>();
        putIfPresent(map, "CHI", chi);
        putIfPresent(map, "ENG", eng);
        putIfPresent(map, "MATH_CP", mathCp);
        putIfPresent(map, "LS_CSD", lsCsd);
        putIfPresent(map, "MATH_M1", mathM1);
        putIfPresent(map, "MATH_M2", mathM2);
        putIfPresent(map, "CLIT", clit);
        putIfPresent(map, "LITENG", liteng);
        putIfPresent(map, "CHIST", chist);
        putIfPresent(map, "ECON", econ);
        putIfPresent(map, "ERS", ers);
        putIfPresent(map, "GEOG", geog);
        putIfPresent(map, "HIST", hist);
        putIfPresent(map, "THS", ths);
        putIfPresent(map, "BIO", bio);
        putIfPresent(map, "CHEM", chem);
        putIfPresent(map, "PHY", phy);
        if (extraWeightsJson != null && !extraWeightsJson.isBlank()) {
            try {
                Map<String, Double> extra = new ObjectMapper().readValue(extraWeightsJson, new TypeReference<Map<String, Double>>() {});
                extra.forEach((k, v) -> { if (k != null && v != null) map.put(k, v); });
            } catch (Exception ignored) {}
        }
        return map;
    }

    private void putIfPresent(Map<String, Double> map, String key, BigDecimal val) {
        map.put(key, val != null ? val.doubleValue() : 1.0);
    }

    @Column(name = "extra_weights_json", columnDefinition = "json") private String extraWeightsJson;
    @Column(name = "min_chi") private Integer minChi;
    @Column(name = "min_eng") private Integer minEng;
    @Column(name = "min_math_cp") private Integer minMathCp;
    @Column(name = "min_m1_m2") private Integer minM1M2;
    @Column(name = "min_cat_b") private Integer minCatB;
    @Column(name = "min_cat_c") private Integer minCatC;
    @Column(name = "elective_1") private String elective1;
    @Column(name = "elective_2") private String elective2;
    @Column(name = "elective_3") private String elective3;

    public Integer getMinChi() { return minChi; }
    public void setMinChi(Integer minChi) { this.minChi = minChi; }
    public Integer getMinEng() { return minEng; }
    public void setMinEng(Integer minEng) { this.minEng = minEng; }
    public Integer getMinMathCp() { return minMathCp; }
    public void setMinMathCp(Integer minMathCp) { this.minMathCp = minMathCp; }
    public Integer getMinM1M2() { return minM1M2; }
    public void setMinM1M2(Integer minM1M2) { this.minM1M2 = minM1M2; }
    public Integer getMinCatB() { return minCatB; }
    public void setMinCatB(Integer minCatB) { this.minCatB = minCatB; }
    public Integer getMinCatC() { return minCatC; }
    public void setMinCatC(Integer minCatC) { this.minCatC = minCatC; }
    public String getElective1() { return elective1; }
    public void setElective1(String elective1) { this.elective1 = elective1; }
    public String getElective2() { return elective2; }
    public void setElective2(String elective2) { this.elective2 = elective2; }
    public String getElective3() { return elective3; }
    public void setElective3(String elective3) { this.elective3 = elective3; }
}
