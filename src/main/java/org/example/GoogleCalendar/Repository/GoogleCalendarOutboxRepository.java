
package org.example.GoogleCalendar.Repository;

import org.example.GoogleCalendar.Entity.GoogleCalendarOutbox;
import org.example.GoogleCalendar.Entity.GoogleCalendarOutboxStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface GoogleCalendarOutboxRepository
        extends JpaRepository<GoogleCalendarOutbox, UUID> {

    List<GoogleCalendarOutbox>
    findTop50ByStatusInAndAvailableAtLessThanEqualOrderByCreatedAtAsc(
            List<GoogleCalendarOutboxStatus> statuses,
            Instant now
    );

    /**
     * Atomically claims a pending task.
     * Only one application instance can claim the same task.
     */
    @Modifying
    @Transactional
    @Query("""
            UPDATE GoogleCalendarOutbox o
            SET o.status = :processing,
                o.lockedAt = :now,
                o.attempts = o.attempts + 1,
                o.updatedAt = :now
            WHERE o.id = :id
              AND o.status = :pending
              AND o.availableAt <= :now
            """)
    int claimPendingTask(
            @Param("id") UUID id,
            @Param("pending") GoogleCalendarOutboxStatus pending,
            @Param("processing") GoogleCalendarOutboxStatus processing,
            @Param("now") Instant now
    );

    /**
     * Releases tasks that were left PROCESSING after an application crash.
     */
    @Modifying
    @Transactional
    @Query("""
            UPDATE GoogleCalendarOutbox o
            SET o.status = :pending,
                o.lockedAt = null,
                o.availableAt = :now,
                o.lastError = :error,
                o.updatedAt = :now
            WHERE o.status = :processing
              AND o.lockedAt IS NOT NULL
              AND o.lockedAt < :staleBefore
            """)
    int releaseStuckTasks(
            @Param("processing") GoogleCalendarOutboxStatus processing,
            @Param("pending") GoogleCalendarOutboxStatus pending,
            @Param("staleBefore") Instant staleBefore,
            @Param("now") Instant now,
            @Param("error") String error
    );
}
