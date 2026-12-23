package org.example.Appointment.DTO;

public record AppointmentCreatedEventForTg (
        Long chatId, String client, String service,
        String date, String time){}
