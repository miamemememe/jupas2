package jupas.data;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "jupas_programme_profiles")
public class ProgrammeProfile {
    @Id
    @Column(name = "jupas_code", length = 16)
    private String jupasCode;

    @Column(name = "sample_size", nullable = false)
    private Integer sampleSize = 0;

    @Column(name = "graduate_sample_size", nullable = false)
    private Integer graduateSampleSize = 0;

    @Column(name = "attributes_json", columnDefinition = "json", nullable = false)
    private String attributesJson;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    public String getJupasCode() { return jupasCode; }
    public void setJupasCode(String jupasCode) { this.jupasCode = jupasCode; }
    public Integer getSampleSize() { return sampleSize; }
    public void setSampleSize(Integer sampleSize) { this.sampleSize = sampleSize; }
    public Integer getGraduateSampleSize() { return graduateSampleSize; }
    public void setGraduateSampleSize(Integer graduateSampleSize) { this.graduateSampleSize = graduateSampleSize; }
    public String getAttributesJson() { return attributesJson; }
    public void setAttributesJson(String attributesJson) { this.attributesJson = attributesJson; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
