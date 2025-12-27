package com.example.dataprocessing.service;

import com.example.dataprocessing.messaging.ProcessingMessage;
import io.minio.GetObjectArgs;
import io.minio.MinioClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.io.InputStream;
import java.io.OutputStream;

@Service
public class FileProcessingService {

    private static final Logger log = LoggerFactory.getLogger(FileProcessingService.class);

    private final MinioClient minioClient;
    private final StringRedisTemplate redisTemplate;
    private final RestClient restClient;
    private final String internalApiKey;

    public FileProcessingService(
            MinioClient minioClient,
            StringRedisTemplate redisTemplate,
            @Value("${file-service.base-url:http://file-service:8081}") String fileServiceBaseUrl,
            @Value("${internal.api-key:}") String internalApiKey,
            @Value("${processing.http.connect-timeout-ms:5000}") long connectTimeoutMs,
            @Value("${processing.http.read-timeout-ms:15000}") long readTimeoutMs
    ) {
        this.minioClient = minioClient;
        this.redisTemplate = redisTemplate;
        this.internalApiKey = internalApiKey;

        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Math.toIntExact(connectTimeoutMs));
        requestFactory.setReadTimeout(Math.toIntExact(readTimeoutMs));

        this.restClient = RestClient.builder()
                .requestFactory(requestFactory)
                .baseUrl(fileServiceBaseUrl)
                .build();
    }

    public void process(ProcessingMessage message) {
        String redisKey = "status:" + message.id();
        redisTemplate.opsForValue().set(redisKey, "PROCESSING");

        try {
            try (InputStream stream = minioClient.getObject(
                    GetObjectArgs.builder()
                            .bucket(message.bucket())
                            .object(message.objectName())
                            .build())) {
                long bytes = stream.transferTo(OutputStream.nullOutputStream());
                log.info("Processed file {} ({} bytes)", message.objectName(), bytes);
            }

            redisTemplate.opsForValue().set(redisKey, "DONE");
            updateFileStatus(message.id(), "DONE");
        } catch (Exception e) {
            log.error("Failed to process file {}", message.objectName(), e);
            redisTemplate.opsForValue().set(redisKey, "FAILED");
            updateFileStatus(message.id(), "FAILED");
            throw new RuntimeException("File processing failed for id=" + message.id(), e);
        }
    }

    private void updateFileStatus(String id, String status) {
        try {
            RestClient.RequestBodySpec request = restClient.patch()
                    .uri("/files/{id}/status", id)
                    .contentType(MediaType.APPLICATION_JSON);

            if (internalApiKey != null && !internalApiKey.isBlank()) {
                request = request.header("X-Internal-Api-Key", internalApiKey);
            }

            request
                    .body("{\"status\":\"" + status + "\"}")
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception e) {
            log.warn("Failed to update status {} for id {} in file-service", status, id, e);
        }
    }
}
