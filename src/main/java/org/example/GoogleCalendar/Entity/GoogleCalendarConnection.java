
package org.example.GoogleCalendar.Entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "google_calendar_connections")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GoogleCalendarConnection {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "specialist_id", nullable = false, unique = true)
    private UUID specialistId;

    @Column(name = "google_email")
    private String googleEmail;

    @Column(name = "calendar_id", nullable = false)
    private String calendarId;

    @Column(name = "access_token_encrypted", nullable = false,
            columnDefinition = "TEXT")
    private String accessTokenEncrypted;

    @Column(name = "refresh_token_encrypted", columnDefinition = "TEXT")
    private String refreshTokenEncrypted;

    @Column(name = "token_expires_at")
    private Instant tokenExpiresAt;

    @Column(name = "sync_token", columnDefinition = "TEXT")
    private String syncToken;

    @Column(name = "channel_id")
    private String channelId;

    @Column(name = "channel_resource_id")
    private String channelResourceId;

    @Column(name = "channel_expires_at")
    private Instant channelExpiresAt;

    @Column(name = "connected_at", nullable = false)
    private Instant connectedAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();

        if (connectedAt == null) {
            connectedAt = now;
        }

        if (updatedAt == null) {
            updatedAt = now;
        }

        if (calendarId == null) {
            calendarId = "primary";
        }
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }
}
