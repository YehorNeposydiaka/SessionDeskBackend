package org.example.Appointment.Repository;

import org.example.Appointment.Entity.Appointment;
import org.example.Appointment.Entity.AppointmentStatus;
import org.example.Appointment.Entity.ClientActivityProjection;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AppointmentRepository
        extends JpaRepository<Appointment, UUID> {

    List<Appointment> findAllBySpecialistIdAndDateBetween(
            UUID specialistId,
            LocalDate startDate,
            LocalDate endDate
    );

    Optional<Appointment> findByIdAndSpecialistId(
            UUID id,
            UUID specialistId
    );

    @EntityGraph(attributePaths = {"service", "specialist", "client"})
    Optional<Appointment> findForGoogleCalendarSyncByIdAndSpecialistId(
            UUID id,
            UUID specialistId
    );

    Optional<Appointment> findByIdAndClientId(
            UUID id,
            UUID clientId
    );

    boolean existsBySpecialistIdAndClientId(
            UUID specialistId,
            UUID clientId
    );

    @Query(
            value = """
                    SELECT
                        a.id AS id,
                        'APPOINTMENT' AS "itemType",
                        a.created_at AS "eventTime",
                        s.service_name AS "titleOrContent",
                        a.date AS "appointmentDate",
                        CAST(a.note AS VARCHAR) AS note,
                        a.start_time AS "startTime",
                        a.end_time AS "endTime",
                        CAST(a.status AS VARCHAR) AS status,
                        a.note AS details
                    FROM appointments a
                    JOIN services s ON s.id = a.service_id
                    WHERE a.specialist_id = :specialistId
                      AND a.client_id = :clientId

                    UNION ALL

                    SELECT
                        n.id AS id,
                        'NOTE' AS "itemType",
                        n.created_at AS "eventTime",
                        n.note_name AS "titleOrContent",
                        CAST(NULL AS DATE) AS "appointmentDate",
                        CAST(n.body AS VARCHAR) AS note,
                        CAST(NULL AS TIME) AS "startTime",
                        CAST(NULL AS TIME) AS "endTime",
                        CAST(NULL AS VARCHAR) AS status,
                        n.attachment_url AS details
                    FROM notes n
                    WHERE n.specialist_id = :specialistId
                      AND n.client_id = :clientId

                    ORDER BY "eventTime" DESC
                    """,
            countQuery = """
                    SELECT count(*) FROM (
                        SELECT a.id
                        FROM appointments a
                        WHERE a.specialist_id = :specialistId
                          AND a.client_id = :clientId

                        UNION ALL

                        SELECT n.id
                        FROM notes n
                        WHERE n.specialist_id = :specialistId
                          AND n.client_id = :clientId
                    ) AS combined_activities
                    """,
            nativeQuery = true
    )
    Page<ClientActivityProjection> findClientActivities(
            @Param("specialistId") UUID specialistId,
            @Param("clientId") UUID clientId,
            Pageable pageable
    );

    Optional<Appointment> findByGoogleEventIdAndSpecialistId(
            String googleEventId,
            UUID specialistId
    );
    Optional<Appointment> findTopBySpecialist_IdAndClient_IdOrderByAppointmentDateDesc(
            UUID specialistId,
            UUID clientId
    );
    List<Appointment> findAllBySpecialist_IdAndStatusAndDateBetween(UUID specialistId, AppointmentStatus status, LocalDate startDate, LocalDate endDate);
}