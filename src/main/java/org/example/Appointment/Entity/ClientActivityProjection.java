package org.example.Appointment.Entity;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.UUID;

public interface ClientActivityProjection {
    UUID getId();

    String getItemType();

    LocalDateTime getEventTime();

    String getTitleOrContent();

    LocalDate getAppointmentDate();

    String getNote();

    LocalTime getStartTime();

    LocalTime getEndTime();

    String getStatus();

    String getDetails();
}