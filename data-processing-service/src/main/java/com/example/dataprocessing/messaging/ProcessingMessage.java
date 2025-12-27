package com.example.dataprocessing.messaging;

public record ProcessingMessage(String id, String objectName, String bucket) {
}
