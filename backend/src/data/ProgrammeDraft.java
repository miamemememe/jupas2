package jupas.data;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "jupas_programmes_draft")
public class ProgrammeDraft {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "draft_id")
    private Long draftId;

    @Column(name = "jupas_code", nullable = false)
    private String jupasCode;

    @Column(name = "source_url")
    private String sourceUrl;

    @Column(name = "review_status", nullable = false)
    private String reviewStatus = "DRAFT";

    private String reviewer;

    @Column(name = "payload_json", columnDefinition = "json", nullable = false)
    private String payloadJson;

    @Column(name = "diff_summary_json", columnDefinition = "json")
    private String diffSummaryJson;

    @Column(name = "reviewed_at")
    private LocalDateTime reviewedAt;

    public Long getDraftId() { return draftId; }
    public String getJupasCode() { return jupasCode; }
    public void setJupasCode(String jupasCode) { this.jupasCode = jupasCode; }
    public String getSourceUrl() { return sourceUrl; }
    public void setSourceUrl(String sourceUrl) { this.sourceUrl = sourceUrl; }
    public String getReviewStatus() { return reviewStatus; }
    public void setReviewStatus(String reviewStatus) { this.reviewStatus = reviewStatus; }
    public String getReviewer() { return reviewer; }
    public void setReviewer(String reviewer) { this.reviewer = reviewer; }
    public String getPayloadJson() { return payloadJson; }
    public void setPayloadJson(String payloadJson) { this.payloadJson = payloadJson; }
    public String getDiffSummaryJson() { return diffSummaryJson; }
    public void setDiffSummaryJson(String diffSummaryJson) { this.diffSummaryJson = diffSummaryJson; }
    public LocalDateTime getReviewedAt() { return reviewedAt; }
    public void setReviewedAt(LocalDateTime reviewedAt) { this.reviewedAt = reviewedAt; }
}
