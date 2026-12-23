package org.example.Appointment.Service;

import org.example.Appointment.DTO.AppointmentCreatedEventForTg;


import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;


@Component
public class TelegramNotifier {
    private static final Logger log = LoggerFactory.getLogger(TelegramNotifier.class);
    private final RestClient http;

    public TelegramNotifier(@Value("${bot.url:http://localhost:8081}") String url,
                            @Value("${bot.api-key}") String apiKey) {
        this.http = RestClient.builder()
                .baseUrl(url)
                .defaultHeader("X-Bot-Key", apiKey)
                .build();
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onCreated(AppointmentCreatedEventForTg event) {
        log.info("Telegram event received, chatId={}", event.chatId());
        try {
            http.post().uri("/api/notify").body(event).retrieve().toBodilessEntity();
            log.info("Telegram notification sent");
        } catch (RestClientException e) {
            log.error("Не вдалося надіслати сповіщення в Telegram", e);
        }
    }
}