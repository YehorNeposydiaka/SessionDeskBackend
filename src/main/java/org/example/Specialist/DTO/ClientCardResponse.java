package org.example.Specialist.DTO;

import org.example.Specialist.DTO.ClientCardTemplateDefinition;

import java.util.Map;
import java.util.UUID;

public record ClientCardResponse(
        UUID clientId,
        int templateVersion,
        ClientCardTemplateDefinition templateDefinition,
        Map<String, Object> answers
) {
}