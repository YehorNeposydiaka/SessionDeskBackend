package org.example.Specialist.Service;

import org.example.Appointment.Entity.Appointment;
import org.example.Appointment.Entity.AppointmentStatus;
import org.example.Appointment.Repository.AppointmentRepository;
import org.example.Specialist.Entity.Specialist;
import org.example.Specialist.Entity.TelegramLinkToken;
import org.example.Specialist.Repository.SpecialistRepository;
import org.example.Specialist.Repository.TelegramLinkTokenRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.security.SecureRandom;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;

@Service
public class TelegramLinkService {
    private final TelegramLinkTokenRepository tokens;
    private final SpecialistRepository specialists;
    private final String botUsername;
    private final SecureRandom random = new SecureRandom();
    private final AppointmentRepository appointmentRepository;

    public TelegramLinkService(TelegramLinkTokenRepository tokens,
                               SpecialistRepository specialists,
                               @Value("${bot.username}") String botUsername,
                               AppointmentRepository appointmentRepository) {
        this.tokens = tokens;
        this.specialists = specialists;
        this.botUsername = botUsername;
        this.appointmentRepository = appointmentRepository;
    }

    @Transactional
    public String createLink(String email) {
        Specialist specialist = specialists.findByEmail(email).orElseThrow();
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        tokens.save(new TelegramLinkToken(token, specialist.getId(),
                Instant.now().plus(Duration.ofMinutes(10))));
        return "https://t.me/" + botUsername + "?start=" + token;
    }

    @Transactional
    public void confirm(String token, Long chatId) {
        TelegramLinkToken link = tokens.findById(token)
                .filter(t -> t.getExpiresAt().isAfter(Instant.now()))
                .orElseThrow(this::invalidToken);

        if (tokens.deleteByToken(token) != 1) throw invalidToken();
        specialists.findById(link.getSpecialistId())
                .orElseThrow()
                .setTelegramChatId(chatId);
    }

    @Transactional(readOnly = true)
    public boolean isConnected(String email) {
        return specialists.findByEmail(email).orElseThrow().getTelegramChatId() != null;
    }

    @Transactional
    public void disconnect(String email) {
        specialists.findByEmail(email).orElseThrow().setTelegramChatId(null);
    }

    public record DayItem(String time, String client, String service) {}

    @Transactional(readOnly = true)
    public List<DayItem> today(Long chatId) {
        Specialist specialist = specialists.findByTelegramChatId(chatId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Not linked"));

        LocalDate today = LocalDate.now(ZoneId.of("Europe/Kyiv"));
        DateTimeFormatter timeFormat = DateTimeFormatter.ofPattern("HH:mm");

        return appointmentRepository
                .findAllBySpecialistIdAndDateBetween(specialist.getId(), today, today)
                .stream()
                .sorted(Comparator.comparing(Appointment::getStartTime))
                .map(a -> new DayItem(
                        timeFormat.format(a.getStartTime()),
                        a.getClient().getName(),
                        a.getService().getServiceName()))
                .toList();
    }

    private ResponseStatusException invalidToken() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid or expired token");
    }
}