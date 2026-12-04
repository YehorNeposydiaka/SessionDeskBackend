package org.example.Client.DTO;

import org.example.Appointment.Entity.ClientStatus;

import java.util.UUID;

public record ClientResponse(
        UUID id,
        String email,
        String name,
        String nickname,
        ClientStatus status
) {}
