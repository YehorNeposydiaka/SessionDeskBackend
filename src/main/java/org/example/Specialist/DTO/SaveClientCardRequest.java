package org.example.Specialist.DTO;

import jakarta.validation.constraints.NotNull;

import java.util.Map;

public record SaveClientCardRequest(
        @NotNull
        Map<String, Object> answers
) {
}