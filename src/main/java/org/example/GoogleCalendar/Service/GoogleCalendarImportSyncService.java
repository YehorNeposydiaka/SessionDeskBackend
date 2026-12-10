package org.example.GoogleCalendar.Service;

import org.example.Appointment.Repository.AppointmentRepository;
import org.example.GoogleCalendar.Entity.GoogleCalendarConnection;
import org.example.GoogleCalendar.Repository.GoogleCalendarConnectionRepository;
import org.example.Specialist.Entity.Specialist;
import org.example.Specialist.Repository.SpecialistRepository;
import org.example.WorkingHours.Entity.ScheduleException;
import org.example.WorkingHours.Entity.ScheduleExceptionType;
import org.example.WorkingHours.Repository.ScheduleExceptionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class GoogleCalendarImportSyncService {

    private static final Logger log =
            LoggerFactory.getLogger(GoogleCalendarImportSyncService.class);

    private final GoogleCalendarConnectionRepository connectionRepository;
    private final GoogleCalendarApiService calendarApiService;
    private final ScheduleExceptionRepository scheduleExceptionRepository;
    private final SpecialistRepository specialistRepository;
    private final AppointmentRepository appointmentRepository;
    private final ZoneId calendarTimeZone;
    private final int pastDays;
    private final int futureDays;

    public GoogleCalendarImportSyncService(
            GoogleCalendarConnectionRepository connectionRepository,
            GoogleCalendarApiService calendarApiService,
            ScheduleExceptionRepository scheduleExceptionRepository,
            SpecialistRepository specialistRepository,
            AppointmentRepository appointmentRepository,
            @Value("${app.google.calendar-time-zone:Europe/Kyiv}")
            String calendarTimeZone,
            @Value("${app.google.sync-past-days:1}")
            int pastDays,
            @Value("${app.google.sync-future-days:365}")
            int futureDays
    ) {
        this.connectionRepository = connectionRepository;
        this.calendarApiService = calendarApiService;
        this.scheduleExceptionRepository = scheduleExceptionRepository;
        this.specialistRepository = specialistRepository;
        this.appointmentRepository = appointmentRepository;
        this.calendarTimeZone = ZoneId.of(calendarTimeZone);
        this.pastDays = pastDays;
        this.futureDays = futureDays;
    }

    @Scheduled(
            fixedDelayString = "${app.google.calendar-sync-delay-ms:60000}"
    )
    public void syncConnectedCalendars() {
        List<GoogleCalendarConnection> connections =
                connectionRepository.findAll();

        for (GoogleCalendarConnection connection : connections) {
            try {
                syncCalendar(connection);
            } catch (Exception exception) {
                log.error(
                        "Google Calendar import failed for specialist {}",
                        connection.getSpecialistId(),
                        exception
                );
            }
        }
    }

    private void syncCalendar(GoogleCalendarConnection connection) {
        LocalDate today = LocalDate.now(calendarTimeZone);
        LocalDate fromDate = today.minusDays(pastDays);
        LocalDate toDate = today.plusDays(futureDays);

        Instant from = fromDate
                .atStartOfDay(calendarTimeZone)
                .toInstant();

        // Google treats timeMax as exclusive; this includes the full toDate.
        Instant to = toDate.plusDays(1)
                .atStartOfDay(calendarTimeZone)
                .toInstant();

        List<Map<String, Object>> googleEvents =
                calendarApiService.listEvents(connection, from, to);

        Map<ExceptionKey, EventTimePart> desiredExceptions =
                new HashMap<>();

        for (Map<String, Object> event : googleEvents) {
            String googleEventId = stringValue(event.get("id"));

            if (googleEventId == null || googleEventId.isBlank()) {
                continue;
            }

            if (isSessionDeskAppointment(
                    event,
                    googleEventId,
                    connection.getSpecialistId()
            )) {
                continue;
            }

            for (EventTimePart part : splitIntoDailyParts(event)) {
                desiredExceptions.put(
                        new ExceptionKey(googleEventId, part.date()),
                        part
                );
            }
        }

        UUID specialistId = connection.getSpecialistId();

        List<ScheduleException> existingExceptions =
                scheduleExceptionRepository
                        .findAllBySpecialistIdAndDateBetween(
                                specialistId,
                                fromDate,
                                toDate
                        );

        Map<ExceptionKey, ScheduleException> existingByKey =
                new HashMap<>();

        for (ScheduleException exception : existingExceptions) {
            String googleEventId = exception.getGoogleEventId();

            if (googleEventId != null && !googleEventId.isBlank()) {
                existingByKey.put(
                        new ExceptionKey(
                                googleEventId,
                                exception.getDate()
                        ),
                        exception
                );
            }
        }

        Set<ExceptionKey> desiredKeys =
                new HashSet<>(desiredExceptions.keySet());

        Specialist specialist = null;

        for (Map.Entry<ExceptionKey, EventTimePart> entry
                : desiredExceptions.entrySet()) {
            ExceptionKey key = entry.getKey();
            EventTimePart part = entry.getValue();

            ScheduleException exception = existingByKey.get(key);

            if (exception == null) {
                if (specialist == null) {
                    specialist = specialistRepository.findById(specialistId)
                            .orElseThrow(() -> new IllegalStateException(
                                    "Specialist not found: " + specialistId
                            ));
                }

                exception = ScheduleException.builder()
                        .specialist(specialist)
                        .googleEventId(key.googleEventId())
                        .date(part.date())
                        .startTime(part.startTime())
                        .endTime(part.endTime())
                        .type(ScheduleExceptionType.BLOCKED)
                        .build();
            } else {
                // Update the exception if the Google event moved or changed.
                exception.setStartTime(part.startTime());
                exception.setEndTime(part.endTime());
                exception.setType(ScheduleExceptionType.BLOCKED);
            }

            scheduleExceptionRepository.save(exception);
        }

        // Remove imported exceptions for deleted or moved Google events.
        // Manual exceptions have no googleEventId and are left untouched.
        for (ScheduleException exception : existingExceptions) {
            String googleEventId = exception.getGoogleEventId();

            if (googleEventId == null || googleEventId.isBlank()) {
                continue;
            }

            ExceptionKey key = new ExceptionKey(
                    googleEventId,
                    exception.getDate()
            );

            if (!desiredKeys.contains(key)) {
                scheduleExceptionRepository.delete(exception);
            }
        }
    }

    private boolean isSessionDeskAppointment(
            Map<String, Object> event,
            String googleEventId,
            UUID specialistId
    ) {
        // SessionDesk creates deterministic Google event IDs with "sd".
        if (googleEventId.startsWith("sd")) {
            return true;
        }

        // Keep skipping appointments created before adding private metadata.
        String description = stringValue(event.get("description"));

        if (description != null
                && description.startsWith("SessionDesk appointment")) {
            return true;
        }

        // Also check the event ID against appointments stored in SessionDesk.
        return appointmentRepository
                .findByGoogleEventIdAndSpecialistId(
                        googleEventId,
                        specialistId
                )
                .isPresent();
    }

    private List<EventTimePart> splitIntoDailyParts(
            Map<String, Object> event
    ) {
        Map<String, Object> start = mapValue(event.get("start"));
        Map<String, Object> end = mapValue(event.get("end"));

        if (start == null || end == null) {
            return List.of();
        }

        String startDate = stringValue(start.get("date"));
        String endDate = stringValue(end.get("date"));

        // All-day event end date is exclusive in Google Calendar.
        if (startDate != null && endDate != null) {
            return allDayParts(
                    LocalDate.parse(startDate),
                    LocalDate.parse(endDate)
            );
        }

        String startDateTime = stringValue(start.get("dateTime"));
        String endDateTime = stringValue(end.get("dateTime"));

        if (startDateTime == null || endDateTime == null) {
            return List.of();
        }

        LocalDateTime startAt = parseGoogleDateTime(start);
        LocalDateTime endAt = parseGoogleDateTime(end);

        if (!endAt.isAfter(startAt)) {
            return List.of();
        }

        return timedParts(startAt, endAt);
    }

    private List<EventTimePart> allDayParts(
            LocalDate startDate,
            LocalDate endDateExclusive
    ) {
        if (!endDateExclusive.isAfter(startDate)) {
            return List.of();
        }

        List<EventTimePart> parts = new ArrayList<>();

        for (LocalDate date = startDate;
             date.isBefore(endDateExclusive);
             date = date.plusDays(1)) {
            parts.add(new EventTimePart(
                    date,
                    LocalTime.MIN,
                    LocalTime.MAX
            ));
        }

        return parts;
    }

    private List<EventTimePart> timedParts(
            LocalDateTime startAt,
            LocalDateTime endAt
    ) {
        List<EventTimePart> parts = new ArrayList<>();

        LocalDate date = startAt.toLocalDate();
        LocalDate lastDate = endAt.toLocalDate();

        while (!date.isAfter(lastDate)) {
            LocalTime partStart = date.equals(startAt.toLocalDate())
                    ? startAt.toLocalTime()
                    : LocalTime.MIN;

            LocalTime partEnd = date.equals(endAt.toLocalDate())
                    ? endAt.toLocalTime()
                    : LocalTime.MAX;

            // Avoid an empty segment when the event ends at midnight.
            if (partEnd.isAfter(partStart)) {
                parts.add(new EventTimePart(
                        date,
                        partStart,
                        partEnd
                ));
            }

            if (date.equals(lastDate)) {
                break;
            }

            date = date.plusDays(1);
        }

        return parts;
    }

    private LocalDateTime parseGoogleDateTime(
            Map<String, Object> dateTimeData
    ) {
        String value = stringValue(dateTimeData.get("dateTime"));

        try {
            return OffsetDateTime.parse(value)
                    .atZoneSameInstant(calendarTimeZone)
                    .toLocalDateTime();
        } catch (DateTimeParseException ignored) {
            String eventTimeZone =
                    stringValue(dateTimeData.get("timeZone"));

            ZoneId sourceZone = eventTimeZone == null
                    ? calendarTimeZone
                    : ZoneId.of(eventTimeZone);

            return LocalDateTime.parse(value)
                    .atZone(sourceZone)
                    .withZoneSameInstant(calendarTimeZone)
                    .toLocalDateTime();
        }
    }

    private Map<String, Object> mapValue(Object value) {
        if (!(value instanceof Map<?, ?> source)) {
            return null;
        }

        Map<String, Object> result = new HashMap<>();

        source.forEach((key, item) -> {
            if (key instanceof String stringKey) {
                result.put(stringKey, item);
            }
        });

        return result;
    }

    private String stringValue(Object value) {
        return value == null ? null : value.toString();
    }

    private record ExceptionKey(
            String googleEventId,
            LocalDate date
    ) {
    }

    private record EventTimePart(
            LocalDate date,
            LocalTime startTime,
            LocalTime endTime
    ) {
    }
}