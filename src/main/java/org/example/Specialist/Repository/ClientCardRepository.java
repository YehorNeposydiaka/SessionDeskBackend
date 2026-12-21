package org.example.Specialist.Repository;

import org.example.Specialist.Entity.ClientCard;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ClientCardRepository extends JpaRepository<ClientCard, UUID> {

    Optional<ClientCard> findBySpecialistClient_Id(UUID specialistClientId);

    boolean existsBySpecialistClient_Id(UUID specialistClientId);

    void deleteBySpecialistClient_Id(UUID specialistClientId);
}