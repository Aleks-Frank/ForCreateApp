package com.example.servicea;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.UUID;

@RestController
public class JobController {
    private final JobStore store;
    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;

    public JobController(JobStore store, RabbitTemplate rabbitTemplate, ObjectMapper objectMapper) {
        this.store = store;
        this.rabbitTemplate = rabbitTemplate;
        this.objectMapper = objectMapper;
    }

    @PostMapping("/jobs")
    public ResponseEntity<JobResponse> createJob(@RequestBody JobRequest request) {
        String id = UUID.randomUUID().toString();
        String createdAt = Instant.now().toString();
        store.create(id, request.topic(), createdAt);

        try {
            String body = objectMapper.writeValueAsString(new JobCreated(id, request.topic(), createdAt));
            rabbitTemplate.convertAndSend(RabbitConfig.TASKS, body, message -> {
                var props = message.getMessageProperties();
                props.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
                props.setContentType("application/json");
                props.setMessageId(id);
                return message;
            });
        } catch (Exception e) {
            store.remove(id);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Broker unavailable: " + e.getMessage(), e);
        }

        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(new JobResponse(id, "ACCEPTED", null, null));
    }

    @GetMapping("/jobs/{id}")
    public JobResponse getJob(@PathVariable String id) {
        JobStore.JobState job = store.get(id);
        if (job == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Job not found");
        }
        return new JobResponse(job.id(), job.status(), job.result(), job.completedAt());
    }
}
