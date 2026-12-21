package org.example.Specialist.DTO;

import org.example.Specialist.DTO.ClientCardTemplateDefinition;

import java.util.UUID;

public record ClientCardTemplateResponse(
        UUID id,
        int templateVersion,
        ClientCardTemplateDefinition templateDefinition
) {
}