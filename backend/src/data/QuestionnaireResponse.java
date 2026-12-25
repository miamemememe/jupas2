package jupas.data;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "questionnaire_responses")
public class QuestionnaireResponse {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false) private String email;
    @Column(name = "first_name", nullable = false) private String firstName;
    @Column(name = "last_name", nullable = false) private String lastName;
    @Column(name = "masked_name", nullable = false) private String maskedName;
    @Column(name = "university_name") private String universityName;
    @Column(name = "sid_prefix") private String sidPrefix;
    @Column(name = "programme_full_name") private String programmeFullName;
    @Column(name = "jupas_code") private String jupasCode;
    @Column(name = "entry_year") private String entryYear;
    @Column(name = "year_of_study") private String yearOfStudy;
    @Column(name = "siblings_count") private String siblingsCount;

    @Column(name = "dse_grades_json", columnDefinition = "json", nullable = false) private String dseGradesJson;
    @Column(name = "physics_topics_json", columnDefinition = "json") private String physicsTopicsJson;
    @Column(name = "interest_fields_json", columnDefinition = "json", nullable = false) private String interestFieldsJson;
    @Column(name = "interest_subjects_json", columnDefinition = "json", nullable = false) private String interestSubjectsJson;
    @Column(name = "uni_opinions_json", columnDefinition = "json") private String uniOpinionsJson;
    @Column(name = "uni_life_goals_json", columnDefinition = "json") private String uniLifeGoalsJson;
    @Column(name = "dept_opinions_json", columnDefinition = "json") private String deptOpinionsJson;
    @Column(name = "work_priorities_json", columnDefinition = "json", nullable = false) private String workPrioritiesJson;
    @Column(name = "graduate_section_json", columnDefinition = "json") private String graduateSectionJson;

    @Column(name = "personality_w") private Integer personalityW;
    @Column(name = "personality_s") private Integer personalityS;
    @Column(name = "personality_c") private Integer personalityC;
    @Column(name = "personality_i") private Integer personalityI;
    @Column(name = "personality_r") private Integer personalityR;
    @Column(name = "personality_e") private Integer personalityE;
    @Column(name = "created_at") private LocalDateTime createdAt = LocalDateTime.now();

    public Long getId() { return id; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getFirstName() { return firstName; }
    public void setFirstName(String firstName) { this.firstName = firstName; }
    public String getLastName() { return lastName; }
    public void setLastName(String lastName) { this.lastName = lastName; }
    public String getMaskedName() { return maskedName; }
    public void setMaskedName(String maskedName) { this.maskedName = maskedName; }
    public String getUniversityName() { return universityName; }
    public void setUniversityName(String universityName) { this.universityName = universityName; }
    public String getSidPrefix() { return sidPrefix; }
    public void setSidPrefix(String sidPrefix) { this.sidPrefix = sidPrefix; }
    public String getProgrammeFullName() { return programmeFullName; }
    public void setProgrammeFullName(String programmeFullName) { this.programmeFullName = programmeFullName; }
    public String getJupasCode() { return jupasCode; }
    public void setJupasCode(String jupasCode) { this.jupasCode = jupasCode; }
    public String getEntryYear() { return entryYear; }
    public void setEntryYear(String entryYear) { this.entryYear = entryYear; }
    public String getYearOfStudy() { return yearOfStudy; }
    public void setYearOfStudy(String yearOfStudy) { this.yearOfStudy = yearOfStudy; }
    public String getSiblingsCount() { return siblingsCount; }
    public void setSiblingsCount(String siblingsCount) { this.siblingsCount = siblingsCount; }
    public String getDseGradesJson() { return dseGradesJson; }
    public void setDseGradesJson(String dseGradesJson) { this.dseGradesJson = dseGradesJson; }
    public String getPhysicsTopicsJson() { return physicsTopicsJson; }
    public void setPhysicsTopicsJson(String physicsTopicsJson) { this.physicsTopicsJson = physicsTopicsJson; }
    public String getInterestFieldsJson() { return interestFieldsJson; }
    public void setInterestFieldsJson(String interestFieldsJson) { this.interestFieldsJson = interestFieldsJson; }
    public String getInterestSubjectsJson() { return interestSubjectsJson; }
    public void setInterestSubjectsJson(String interestSubjectsJson) { this.interestSubjectsJson = interestSubjectsJson; }
    public String getUniOpinionsJson() { return uniOpinionsJson; }
    public void setUniOpinionsJson(String uniOpinionsJson) { this.uniOpinionsJson = uniOpinionsJson; }
    public String getUniLifeGoalsJson() { return uniLifeGoalsJson; }
    public void setUniLifeGoalsJson(String uniLifeGoalsJson) { this.uniLifeGoalsJson = uniLifeGoalsJson; }
    public String getDeptOpinionsJson() { return deptOpinionsJson; }
    public void setDeptOpinionsJson(String deptOpinionsJson) { this.deptOpinionsJson = deptOpinionsJson; }
    public String getWorkPrioritiesJson() { return workPrioritiesJson; }
    public void setWorkPrioritiesJson(String workPrioritiesJson) { this.workPrioritiesJson = workPrioritiesJson; }
    public String getGraduateSectionJson() { return graduateSectionJson; }
    public void setGraduateSectionJson(String graduateSectionJson) { this.graduateSectionJson = graduateSectionJson; }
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
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
