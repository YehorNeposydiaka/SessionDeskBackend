package org.example.Specialist.DTO;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.example.Specialist.DTO.ClientCardTemplateDefinition;

public record SaveClientCardTemplateRequest(
        @NotNull @Valid
        ClientCardTemplateDefinition templateDefinition
) {
}