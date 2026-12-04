
package org.example.GoogleCalendar.Repository;

import org.example.GoogleCalendar.Entity.GoogleCalendarConnection;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface GoogleCalendarConnectionRepository
        extends JpaRepository<GoogleCalendarConnection, UUID> {

    Optional<GoogleCalendarConnection> findBySpecialistId(UUID specialistId);

    boolean existsBySpecialistId(UUID specialistId);

    void deleteBySpecialistId(UUID specialistId);
}
