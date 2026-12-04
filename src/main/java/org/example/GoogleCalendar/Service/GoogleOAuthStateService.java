
package org.example.GoogleCalendar.Service;

import org.example.GoogleCalendar.Entity.GoogleOAuthState;
import org.example.GoogleCalendar.Repository.GoogleOAuthStateRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

@Service
public class GoogleOAuthStateService {

    private final GoogleOAuthStateRepository repository;
    private final SecureRandom secureRandom = new SecureRandom();

    public GoogleOAuthStateService(
            GoogleOAuthStateRepository repository
    ) {
        this.repository = repository;
    }

    @Transactional
    public String createState(UUID specialistId) {

        byte[] randomBytes = new byte[32];
        secureRandom.nextBytes(randomBytes);

        String state = Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(randomBytes);

        GoogleOAuthState entity = GoogleOAuthState.builder()
                .specialistId(specialistId)
                .stateHash(hash(state))
                .expiresAt(Instant.now().plus(10, ChronoUnit.MINUTES))
                .build();

        repository.save(entity);

        return state;
    }

    @Transactional
    public UUID consumeState(String state) {

        if (state == null || state.isBlank()) {
            throw new IllegalArgumentException("OAuth state is missing");
        }

        String stateHash = hash(state);
        Instant now = Instant.now();

        int updated = repository.consumeState(stateHash, now);

        if (updated != 1) {
            throw new IllegalArgumentException(
                    "OAuth state is invalid, expired or already used"
            );
        }

        return repository.findByStateHash(stateHash)
                .map(GoogleOAuthState::getSpecialistId)
                .orElseThrow(() ->
                        new IllegalArgumentException("OAuth state not found")
                );
    }

    private String hash(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");

            return HexFormat.of().formatHex(
                    digest.digest(value.getBytes(StandardCharsets.UTF_8))
            );

        } catch (Exception exception) {
            throw new IllegalStateException(
                    "Failed to hash OAuth state",
                    exception
            );
        }
    }
}
