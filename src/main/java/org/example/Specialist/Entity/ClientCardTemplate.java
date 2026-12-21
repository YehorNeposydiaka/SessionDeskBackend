package org.example.Specialist.Entity;

import jakarta.persistence.*;
import lombok.*;
import org.example.Specialist.DTO.ClientCardTemplateDefinition;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "client_card_template")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ClientCardTemplate {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "specialist_id", nullable = false, unique = true)
    private Specialist specialist;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(
            name = "template_definition",
            columnDefinition = "jsonb",
            nullable = false
    )
    @Builder.Default
    private ClientCardTemplateDefinition templateDefinition =
            new ClientCardTemplateDefinition(java.util.List.of());

    @Column(name = "template_version", nullable = false)
    @Builder.Default
    private int templateVersion = 1;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
    }
}
