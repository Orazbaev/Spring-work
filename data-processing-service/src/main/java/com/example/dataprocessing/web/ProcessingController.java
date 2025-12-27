package com.example.dataprocessing.web;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping(path = "/process", produces = MediaType.APPLICATION_JSON_VALUE)
public class ProcessingController {

    private final StringRedisTemplate redisTemplate;

    public ProcessingController(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    @GetMapping("/status/{id}")
    public Map<String, String> status(@PathVariable("id") String id) {
        String value = redisTemplate.opsForValue().get("status:" + id);
        String status = value != null ? value : "PENDING";
        return Map.of("id", id, "status", status);
    }
}
