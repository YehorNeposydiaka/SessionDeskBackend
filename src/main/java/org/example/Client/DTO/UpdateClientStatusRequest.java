package org.example.Client.DTO;

import org.example.Appointment.Entity.ClientStatus;

public record UpdateClientStatusRequest(
        ClientStatus status
) {}