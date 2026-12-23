package org.example.Appointment.DTO;

public record AppointmentCreatedEventForTg (
        Long chatId, String client, String nickname, String service,
        String date, String timeFrom, String timeTo){}
