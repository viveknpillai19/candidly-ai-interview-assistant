package ai.candidly.domain;

import jakarta.persistence.*;
import lombok.Data;

import java.time.Instant;
import java.util.Map;

@Entity
@Data
@Table(name = "resume_analysis")
public class ResumeAnalysis {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String s3Bucket;
    private String s3Key;

    @Column(length = 5000)
    private String jobDescription;

    private Double matchScore;

    @Column(columnDefinition = "jsonb")
    private String detailsJson; // store full analysis payload as JSON string

    private Instant createdAt = Instant.now();

    // getters/setters omitted for brevity
}
