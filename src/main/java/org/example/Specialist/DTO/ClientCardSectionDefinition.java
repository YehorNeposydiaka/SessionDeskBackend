package org.example.Specialist.DTO;

import java.util.List;
import java.util.UUID;

public record ClientCardSectionDefinition(
        UUID id,
        String title,
        int order,
        List<ClientCardFieldDefinition> fields
) {
    public ClientCardSectionDefinition {
        fields = fields == null ? List.of() : List.copyOf(fields);
    }
}