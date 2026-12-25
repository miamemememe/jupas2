package jupas.data;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "jupas_programmes")
public class Programme {
    @Id
    @Column(name = "programme_id")
    private Integer programmeId;

    @Column(name = "category_id")
    private Integer categoryId;

    @Column(nullable = false)
    private String institution;

    @Column(name = "jupas_code", nullable = false, unique = true)
    private String jupasCode;

    @Column(name = "name_en", nullable = false)
    private String nameEn;

    @Column(name = "name_zh", nullable = false)
    private String nameZh;

    @Column(name = "calculation_method_id", nullable = false)
    private Integer calculationMethodId;

    @Column(name = "upper_quartile")
    private BigDecimal upperQuartile;

    private BigDecimal median;

    @Column(name = "lower_quartile")
    private BigDecimal lowerQuartile;

    @Column(name = "average_score")
    private BigDecimal averageScore;

    @Column(name = "remark_en", columnDefinition = "text")
    private String remarkEn;

    @Column(name = "remark_zh", columnDefinition = "text")
    private String remarkZh;

    @Column(name = "min_requirements_json", columnDefinition = "json")
    private String minRequirementsJson;

    @Column(name = "personality_w") private Integer personalityW;
    @Column(name = "personality_s") private Integer personalityS;
    @Column(name = "personality_c") private Integer personalityC;
    @Column(name = "personality_i") private Integer personalityI;
    @Column(name = "personality_r") private Integer personalityR;
    @Column(name = "personality_e") private Integer personalityE;

    @Column(name = "type")
    private String disciplineType;

    public Integer getProgrammeId() { return programmeId; }
    public void setProgrammeId(Integer programmeId) { this.programmeId = programmeId; }
    public Integer getCategoryId() { return categoryId; }
    public void setCategoryId(Integer categoryId) { this.categoryId = categoryId; }
    public String getInstitution() { return institution; }
    public void setInstitution(String institution) { this.institution = institution; }
    public String getJupasCode() { return jupasCode; }
    public void setJupasCode(String jupasCode) { this.jupasCode = jupasCode; }
    public String getNameEn() { return nameEn; }
    public void setNameEn(String nameEn) { this.nameEn = nameEn; }
    public String getNameZh() { return nameZh; }
    public void setNameZh(String nameZh) { this.nameZh = nameZh; }
    public Integer getCalculationMethodId() { return calculationMethodId; }
    public void setCalculationMethodId(Integer calculationMethodId) { this.calculationMethodId = calculationMethodId; }
    public BigDecimal getUpperQuartile() { return upperQuartile; }
    public void setUpperQuartile(BigDecimal upperQuartile) { this.upperQuartile = upperQuartile; }
    public BigDecimal getMedian() { return median; }
    public void setMedian(BigDecimal median) { this.median = median; }
    public BigDecimal getLowerQuartile() { return lowerQuartile; }
    public void setLowerQuartile(BigDecimal lowerQuartile) { this.lowerQuartile = lowerQuartile; }
    public BigDecimal getAverageScore() { return averageScore; }
    public void setAverageScore(BigDecimal averageScore) { this.averageScore = averageScore; }
    public String getRemarkEn() { return remarkEn; }
    public void setRemarkEn(String remarkEn) { this.remarkEn = remarkEn; }
    public String getRemarkZh() { return remarkZh; }
    public void setRemarkZh(String remarkZh) { this.remarkZh = remarkZh; }
    public String getMinRequirementsJson() { return minRequirementsJson; }
    public void setMinRequirementsJson(String minRequirementsJson) { this.minRequirementsJson = minRequirementsJson; }
    public Integer getPersonalityW() { return personalityW; }
    public void setPersonalityW(Integer personalityW) { this.personalityW = personalityW; }
    public Integer getPersonalityS() { return personalityS; }
    public void setPersonalityS(Integer personalityS) { this.personalityS = personalityS; }
    public Integer getPersonalityC() { return personalityC; }
    public void setPersonalityC(Integer personalityC) { this.personalityC = personalityC; }
    public Integer getPersonalityI() { return personalityI; }
    public void setPersonalityI(Integer personalityI) { this.personalityI = personalityI; }
    public Integer getPersonalityR() { return personalityR; }
    public void setPersonalityR(Integer personalityR) { this.personalityR = personalityR; }
    public Integer getPersonalityE() { return personalityE; }
    public void setPersonalityE(Integer personalityE) { this.personalityE = personalityE; }
    public String getDisciplineType() { return disciplineType; }
    public void setDisciplineType(String disciplineType) { this.disciplineType = disciplineType; }
}
