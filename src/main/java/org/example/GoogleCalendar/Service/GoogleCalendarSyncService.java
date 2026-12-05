package org.example.GoogleCalendar.Service;

import org.example.Appointment.Entity.Appointment;
import org.example.Appointment.Entity.AppointmentStatus;
import org.example.Appointment.Repository.AppointmentRepository;
import org.example.GoogleCalendar.Entity.GoogleCalendarConnection;
import org.example.GoogleCalendar.Entity.GoogleCalendarOperation;
import org.example.GoogleCalendar.Entity.GoogleCalendarOutbox;
import org.example.GoogleCalendar.Entity.GoogleCalendarOutboxStatus;
import org.example.GoogleCalendar.Repository.GoogleCalendarConnectionRepository;
import org.example.GoogleCalendar.Repository.GoogleCalendarOutboxRepository;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class GoogleCalendarSyncService {

    private static final int MAX_ATTEMPTS = 10;

    // Завдання, заблоковане довше цього часу, вважається покинутим.
    private static final Duration LOCK_TIMEOUT = Duration.ofMinutes(10);

    private final GoogleCalendarOutboxRepository outboxRepository;
    private final AppointmentRepository appointmentRepository;
    private final GoogleCalendarConnectionRepository connectionRepository;
    private final GoogleCalendarApiService calendarApiService;

    public GoogleCalendarSyncService(
            GoogleCalendarOutboxRepository outboxRepository,
            AppointmentRepository appointmentRepository,
            GoogleCalendarConnectionRepository connectionRepository,
            GoogleCalendarApiService calendarApiService
    ) {
        this.outboxRepository = outboxRepository;
        this.appointmentRepository = appointmentRepository;
        this.connectionRepository = connectionRepository;
        this.calendarApiService = calendarApiService;
    }

    /**
     * Обробляє до 50 завдань синхронізації зі статусом PENDING.
     */
    public void processPendingTasks() {
        Instant now = Instant.now();

        outboxRepository.releaseStuckTasks(
                GoogleCalendarOutboxStatus.PROCESSING,
                GoogleCalendarOutboxStatus.PENDING,
                now.minus(LOCK_TIMEOUT),
                now,
                "Task was released after being stuck in PROCESSING"
        );

        List<GoogleCalendarOutbox> tasks =
                outboxRepository
                        .findTop50ByStatusInAndAvailableAtLessThanEqualOrderByCreatedAtAsc(
                                List.of(GoogleCalendarOutboxStatus.PENDING),
                                now
                        );

        for (GoogleCalendarOutbox task : tasks) {
            processTask(task.getId());
        }
    }

    /**
     * Атомарно забирає та обробляє одне завдання.
     */
    public void processTask(UUID taskId) {
        Instant now = Instant.now();

        int claimed = outboxRepository.claimPendingTask(
                taskId,
                GoogleCalendarOutboxStatus.PENDING,
                GoogleCalendarOutboxStatus.PROCESSING,
                now
        );

        if (claimed == 0) {
            return;
        }

        GoogleCalendarOutbox task = outboxRepository
                .findById(taskId)
                .orElse(null);

        if (task == null) {
            return;
        }

        try {
            synchronize(task);

            task.setStatus(GoogleCalendarOutboxStatus.DONE);
            task.setProcessedAt(Instant.now());
            task.setLockedAt(null);
            task.setLastError(null);

        } catch (Exception exception) {
            handleFailure(task, exception);
        }

        outboxRepository.save(task);
    }

    private void synchronize(GoogleCalendarOutbox task) {
        Appointment appointment = appointmentRepository
                .findForGoogleCalendarSyncByIdAndSpecialistId(
                        task.getAppointmentId(),
                        task.getSpecialistId()
                )
                .orElse(null);

        if (appointment == null) {
            // Запис уже видалений. Синхронізувати його більше не потрібно.
            return;
        }

        GoogleCalendarConnection connection = connectionRepository
                .findBySpecialistId(task.getSpecialistId())
                .orElseThrow(() -> new IllegalStateException(
                        "Specialist has no connected Google Calendar"
                ));

        if (task.getOperation() == GoogleCalendarOperation.DELETE) {
            String eventId = appointment.getGoogleEventId();

            if (eventId != null && !eventId.isBlank()) {
                calendarApiService.deleteEvent(eventId, connection);

                appointment.setGoogleEventId(null);
                appointmentRepository.save(appointment);
            }

            return;
        }

        if (task.getOperation() == GoogleCalendarOperation.UPSERT) {
            if (appointment.getStatus() == AppointmentStatus.CANCELLED
                    || appointment.getStatus() == AppointmentStatus.DELETED) {
                return;
            }

            String eventId = calendarApiService.upsertEvent(
                    appointment,
                    connection
            );

            appointment.setGoogleEventId(eventId);
            appointmentRepository.save(appointment);
        }
    }

    private void handleFailure(
            GoogleCalendarOutbox task,
            Exception exception
    ) {
        task.setLockedAt(null);
        task.setLastError(getErrorMessage(exception));

        if (task.getAttempts() >= MAX_ATTEMPTS) {
            task.setStatus(GoogleCalendarOutboxStatus.FAILED);
            task.setProcessedAt(Instant.now());
            return;
        }

        task.setStatus(GoogleCalendarOutboxStatus.PENDING);

        // Повторні спроби: 10, 20, 40, 80... секунд, максимум одна година.
        long delaySeconds = Math.min(
                10L * (1L << Math.min(task.getAttempts() - 1, 8)),
                3600L
        );

        task.setAvailableAt(
                Instant.now().plusSeconds(delaySeconds)
        );
    }

    private String getErrorMessage(Exception exception) {
        String message = exception.getMessage();

        if (message == null || message.isBlank()) {
            return exception.getClass().getSimpleName();
        }

        return message.length() > 2000
                ? message.substring(0, 2000)
                : message;
    }
}