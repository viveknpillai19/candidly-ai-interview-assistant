package ai.candidly.service;

import ai.candidly.domain.ResumeAnalysis;
import ai.candidly.domain.ResumeAnalysisRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import java.util.Map;

@Service
public class ResumeAnalysisService {
    private final ResumeAnalysisRepository repo;
    private final ObjectMapper mapper = new ObjectMapper();

    public ResumeAnalysisService(ResumeAnalysisRepository repo) { this.repo = repo; }

    public ResumeAnalysis save(String bucket, String key, String jd, Map<String,Object> analysis) {
        var entity = new ResumeAnalysis();
        entity.setS3Bucket(bucket);
        entity.setS3Key(key);
        entity.setJobDescription(jd);
        Object score = analysis.get("match_score");
        if (score instanceof Number n) entity.setMatchScore(n.doubleValue());
        try {
            entity.setDetailsJson(mapper.writeValueAsString(analysis));
        } catch (Exception e) {
            entity.setDetailsJson("{}");
        }
        return repo.save(entity);
    }
}
