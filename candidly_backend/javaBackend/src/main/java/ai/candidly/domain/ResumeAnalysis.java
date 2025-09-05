package ai.candidly.domain;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.JdbcTypeCode; // <-- Import this
import org.hibernate.type.SqlTypes; // <-- And this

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

    // Map will be serialized as JSON to jsonb column
    @JdbcTypeCode(SqlTypes.JSON) // <-- This is the fix
    @Column(columnDefinition = "jsonb")
    private Map<String, Object> detailsJson;

    private Instant createdAt = Instant.now();

}