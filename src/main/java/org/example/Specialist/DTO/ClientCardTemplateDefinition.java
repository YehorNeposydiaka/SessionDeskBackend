package org.example.Specialist.DTO;

import java.util.List;

public record ClientCardTemplateDefinition(
        List<ClientCardSectionDefinition> sections
) {
    public ClientCardTemplateDefinition {
        sections = sections == null ? List.of() : List.copyOf(sections);
    }
}