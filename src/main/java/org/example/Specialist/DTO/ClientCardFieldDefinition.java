package org.example.Specialist.DTO;

import org.example.Specialist.Entity.ClientCardFieldType;

import java.util.List;
import java.util.UUID;

public record ClientCardFieldDefinition(
        UUID id,
        String label,
        String description,
        String placeholder,
        ClientCardFieldType type,
        boolean required,
        int order,
        List<ClientCardFieldOption> options
) {
    public ClientCardFieldDefinition {
        options = options == null ? List.of() : List.copyOf(options);
    }
}