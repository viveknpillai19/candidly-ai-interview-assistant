package ai.candidly.web;

import ai.candidly.service.AnalyzeClient;
import ai.candidly.service.ResumeAnalysisService;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Step 2 controller:
 * - POST /resume/upload                : Upload file -> MinIO
 * - POST /resume/upload-and-analyze    : Upload -> call Python -> persist -> return id + details
 */
@RestController
@RequestMapping("/resume")
public class ResumeController {

    private static final Logger log = LoggerFactory.getLogger(ResumeController.class);

    private final MinioClient minio;
    private final String bucket;
    private final AnalyzeClient analyzeClient;
    private final ResumeAnalysisService resumeAnalysisService;

    public ResumeController(
            MinioClient minio,
            @Value("${S3_BUCKET}") String bucket,
            AnalyzeClient analyzeClient,
            ResumeAnalysisService resumeAnalysisService
    ) {
        this.minio = minio;
        this.bucket = bucket;
        this.analyzeClient = analyzeClient;
        this.resumeAnalysisService = resumeAnalysisService;
    }

    /**
     * Upload a resume file to S3 (MinIO) and return object metadata.
     */
    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<UploadResponse> upload(@RequestPart("file") MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Empty or missing file");
        }

        String key = buildObjectKey(file.getOriginalFilename());
        try {
            minio.putObject(
                    PutObjectArgs.builder()
                            .bucket(bucket)
                            .object(key)
                            .contentType(safeContentType(file.getContentType()))
                            .stream(file.getInputStream(), file.getSize(), -1)
                            .build()
            );
            log.info("Uploaded resume to s3://{}/{}", bucket, key);

            return ResponseEntity.ok(new UploadResponse(
                    bucket,
                    key,
                    file.getSize(),
                    safeContentType(file.getContentType())
            ));
        } catch (Exception e) {
            log.error("Failed to upload to MinIO", e);
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Upload failed");
        }
    }

    /**
     * Upload a resume, call Python analyzer, persist to Postgres, return DB id + results.
     *
     * Multipart form fields:
     * - file            : the resume (pdf/docx)
     * - jobDescription  : plain text JD
     */
    @PostMapping(value = "/upload-and-analyze", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<UploadAndAnalyzeResponse> uploadAndAnalyze(
            @RequestPart("file") MultipartFile file,
            @RequestPart("jobDescription") String jobDescription
    ) {
        if (file == null || file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Empty or missing file");
        }
        if (jobDescription == null || jobDescription.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "jobDescription is required");
        }

        String key = buildObjectKey(file.getOriginalFilename());
        String contentType = safeContentType(file.getContentType());
        long size = file.getSize();

        try {
            // 1) Upload to S3 (MinIO)
            minio.putObject(
                    PutObjectArgs.builder()
                            .bucket(bucket)
                            .object(key)
                            .contentType(contentType)
                            .stream(file.getInputStream(), size, -1)
                            .build()
            );
            log.info("Uploaded resume to s3://{}/{} ({} bytes)", bucket, key, size);

            // 2) Call Python analyzer
            Map<String, Object> analysis = analyzeClient.analyze(bucket, key, jobDescription);
            log.debug("Analyzer response: {}", analysis);

            // 3) Persist in Postgres (returns saved entity with id)
            var saved = resumeAnalysisService.save(bucket, key, jobDescription, analysis);

            // 4) Return combined payload
            return ResponseEntity.ok(new UploadAndAnalyzeResponse(
                    saved.getId(),
                    new UploadResponse(bucket, key, size, contentType),
                    analysis
            ));

        } catch (ResponseStatusException rse) {
            throw rse; // propagate 4xx/5xx with our message
        } catch (Exception e) {
            log.error("upload-and-analyze failed", e);
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "upload-and-analyze failed");
        }
    }

    // ---------- helpers & response types ----------

    private String buildObjectKey(String originalName) {
        String ext = StringUtils.getFilenameExtension(originalName);
        String safeExt = (ext == null || ext.isBlank()) ? "bin" : ext.toLowerCase();
        return "resumes/%s_%d.%s".formatted(UUID.randomUUID(), Instant.now().toEpochMilli(), safeExt);
    }

    private String safeContentType(String ct) {
        return (ct == null || ct.isBlank()) ? "application/octet-stream" : ct;
    }

    /**
     * Minimal typed response for /resume/upload
     */
    public record UploadResponse(
            String bucket,
            String key,
            long size,
            String contentType
    ) {}

    /**
     * Combined response for /resume/upload-and-analyze
     */
    public record UploadAndAnalyzeResponse(
            Long id,
            UploadResponse upload,
            Map<String, Object> analysis
    ) {}
}
