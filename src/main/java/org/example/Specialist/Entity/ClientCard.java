package org.example.Specialist.Entity;

import jakarta.persistence.*;
import lombok.*;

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
}
