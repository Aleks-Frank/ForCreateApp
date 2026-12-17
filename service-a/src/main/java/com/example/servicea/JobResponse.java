package com.example.servicea;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record JobResponse(String id, String status, String result, String completedAt) {
}
