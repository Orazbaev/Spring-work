package com.example.dataprocessing.messaging;

import com.example.dataprocessing.service.FileProcessingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
public class ProcessingListener {

    private static final Logger log = LoggerFactory.getLogger(ProcessingListener.class);
    private final FileProcessingService fileProcessingService;
    private final StringRedisTemplate redisTemplate;

    public ProcessingListener(FileProcessingService fileProcessingService, StringRedisTemplate redisTemplate) {
        this.fileProcessingService = fileProcessingService;
        this.redisTemplate = redisTemplate;
    }

    @RabbitListener(queues = "${app.rabbit.queue:file.processing}")
    public void handleMessage(ProcessingMessage payload) {
        if (payload == null || payload.id() == null || payload.id().isBlank()) {
            throw new IllegalArgumentException("Message id is required");
        }

        String statusKey = "status:" + payload.id();
        String status = redisTemplate.opsForValue().get(statusKey);
        if ("DONE".equalsIgnoreCase(status)) {
            log.info("Skipping task {} (already DONE)", payload.id());
            return;
        }

        String lockKey = "lock:processing:" + payload.id();
        Boolean acquired = redisTemplate.opsForValue().setIfAbsent(lockKey, "1", Duration.ofMinutes(10));
        if (Boolean.FALSE.equals(acquired)) {
            log.info("Skipping task {} (already being processed)", payload.id());
            return;
        }

        log.info("Processing task: {}", payload);
        try {
            fileProcessingService.process(payload);
        } finally {
            redisTemplate.delete(lockKey);
        }
    }
}
