package ai.candidly.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.Map;

@Component
public class AnalyzeClient {
    private final RestClient http;
    public AnalyzeClient(@Value("${PYTHON_API_BASE}") String base) {
        this.http = RestClient.builder().baseUrl(base).build();
    }
    public Map<String,Object> analyze(String bucket, String key, String jd) {
        var body = Map.of("s3_bucket", bucket, "s3_key", key, "job_description", jd);
        return http.post().uri("/resume/analyze")
                .contentType(MediaType.APPLICATION_JSON)
                .body(body).retrieve().body(Map.class);
    }
}
