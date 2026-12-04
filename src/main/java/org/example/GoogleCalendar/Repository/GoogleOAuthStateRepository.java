
package org.example.GoogleCalendar.Repository;

import org.example.GoogleCalendar.Entity.GoogleOAuthState;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface GoogleOAuthStateRepository
        extends JpaRepository<GoogleOAuthState, UUID> {

    Optional<GoogleOAuthState> findByStateHash(String stateHash);

    @Modifying
    @Query("""
            UPDATE GoogleOAuthState s
            SET s.usedAt = :now
            WHERE s.stateHash = :stateHash
              AND s.usedAt IS NULL
              AND s.expiresAt > :now
            """)
    int consumeState(
            @Param("stateHash") String stateHash,
            @Param("now") Instant now
    );

    void deleteAllByExpiresAtBefore(Instant instant);
}
