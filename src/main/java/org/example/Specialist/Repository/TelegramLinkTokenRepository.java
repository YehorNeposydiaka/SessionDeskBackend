package org.example.Specialist.Repository;

import org.example.Specialist.Entity.TelegramLinkToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TelegramLinkTokenRepository extends JpaRepository<TelegramLinkToken, String> {
    @Modifying
    @Query("delete from TelegramLinkToken t where t.token = :token")
    int deleteByToken(@Param("token") String token);
}