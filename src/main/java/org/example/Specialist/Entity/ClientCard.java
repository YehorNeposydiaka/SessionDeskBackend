package org.example.Specialist.Entity;

import jakarta.persistence.*;
import lombok.*;
import org.example.Appointment.Entity.SpecialistClient;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "client_card")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ClientCard {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "specialist_client_id",
            nullable = false,
            unique = true
    )
    private SpecialistClient specialistClient;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(
            name = "answers",
            columnDefinition = "jsonb",
            nullable = false
    )
    @Builder.Default
    private Map<String, Object> answers = new HashMap<>();

    @Column(name = "template_version", nullable = false)
    @Builder.Default
    private int templateVersion = 1;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();

        if (createdAt == null) {
            createdAt = now;
        }

        if (updatedAt == null) {
            updatedAt = now;
        }

        if (answers == null) {
            answers = new HashMap<>();
        }

        if (templateVersion < 1) {
            templateVersion = 1;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}