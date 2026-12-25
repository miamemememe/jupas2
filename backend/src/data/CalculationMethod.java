package jupas.data;

import jakarta.persistence.*;

@Entity
@Table(name = "jupas_calculation_methods")
public class CalculationMethod {
    @Id
    @Column(name = "calculation_method_id")
    private Integer calculationMethodId;

    @Column(nullable = false)
    private String name;

    @Column(name = "rule_config_json", columnDefinition = "json")
    private String ruleConfigJson;

    public Integer getCalculationMethodId() { return calculationMethodId; }
    public void setCalculationMethodId(Integer id) { this.calculationMethodId = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getRuleConfigJson() { return ruleConfigJson; }
    public void setRuleConfigJson(String ruleConfigJson) { this.ruleConfigJson = ruleConfigJson; }
}
