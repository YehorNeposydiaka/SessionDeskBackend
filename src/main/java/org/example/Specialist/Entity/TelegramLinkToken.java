package org.example.Specialist.Entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "telegram_link_tokens")
public class TelegramLinkToken {
    @Id
    private String token;
    private UUID specialistId;
    private Instant expiresAt;

    protected TelegramLinkToken() {}

    public TelegramLinkToken(String token, UUID specialistId, Instant expiresAt) {
        this.token = token;
        this.specialistId = specialistId;
        this.expiresAt = expiresAt;
    }

    public UUID getSpecialistId() { return specialistId; }
    public Instant getExpiresAt() { return expiresAt; }
}