package org.example.Specialist.Repository;

import org.example.Specialist.Entity.ClientCardTemplate;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ClientCardTemplateRepository
        extends JpaRepository<ClientCardTemplate, UUID> {

    Optional<ClientCardTemplate> findBySpecialist_Id(UUID specialistId);

    boolean existsBySpecialist_Id(UUID specialistId);

    void deleteBySpecialist_Id(UUID specialistId);
}