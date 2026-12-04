package org.example.Client.DTO;

import jakarta.validation.constraints.Size;

public record UpdateClientRequest (
        @Size(max = 50)
        String name,

        @Size(max = 100)
        String nickname
){}
