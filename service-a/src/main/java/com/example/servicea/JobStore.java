package com.example.servicea;

import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class JobStore {
    private final Map<String, JobState> jobs = new ConcurrentHashMap<>();

    public void create(String id, String topic, String createdAt) {
        jobs.put(id, new JobState(id, topic, "ACCEPTED", null, createdAt, null));
    }

    public void complete(String id, String result, String completedAt) {
        jobs.computeIfPresent(id, (key, job) ->
                new JobState(job.id(), job.topic(), "DONE", result, job.createdAt(), completedAt));
    }

    public JobState get(String id) {
        return jobs.get(id);
    }

    public void remove(String id) {
        jobs.remove(id);
    }

    public record JobState(String id, String topic, String status, String result,
                           String createdAt, String completedAt) {
    }
}
