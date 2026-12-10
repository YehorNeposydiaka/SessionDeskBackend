package org.example.GoogleCalendar.Service;

import org.example.Appointment.Entity.Appointment;
import org.example.GoogleCalendar.Entity.GoogleCalendarConnection;
import org.example.GoogleCalendar.Repository.GoogleCalendarConnectionRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriUtils;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.ArrayList;
import java.util.List;

@Service
public class GoogleCalendarApiService {

    private static final String TOKEN_URL =
            "https://oauth2.googleapis.com/token";

    private static final String CALENDAR_API_URL =
            "https://www.googleapis.com/calendar/v3/calendars/";

    private static final DateTimeFormatter GOOGLE_DATE_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX");

    private final RestClient restClient;
    private final GoogleCalendarConnectionRepository connectionRepository;
    private final GoogleTokenEncryptionService encryptionService;

    private final String clientId;
    private final String clientSecret;
    private final ZoneId calendarTimeZone;

    public GoogleCalendarApiService(
            RestClient.Builder restClientBuilder,
            GoogleCalendarConnectionRepository connectionRepository,
            GoogleTokenEncryptionService encryptionService,
            @Value("${app.google.client-id}") String clientId,
            @Value("${app.google.client-secret}") String clientSecret,
            @Value("${app.google.calendar-time-zone:Europe/Kyiv}")
            String calendarTimeZone
    ) {
        this.restClient = restClientBuilder.build();
        this.connectionRepository = connectionRepository;
        this.encryptionService = encryptionService;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.calendarTimeZone = ZoneId.of(calendarTimeZone);
    }

    /**
     * Creates a Google Calendar event or updates an existing one.
     *
     * @return Google Calendar event ID.
     */
    public String upsertEvent(
            Appointment appointment,
            GoogleCalendarConnection connection
    ) {
        String accessToken = getValidAccessToken(connection);

        String calendarId = UriUtils.encodePathSegment(
                connection.getCalendarId(),
                StandardCharsets.UTF_8
        );

        String url = CALENDAR_API_URL + calendarId + "/events";

        Map<String, Object> event = buildEvent(appointment);
        String googleEventId = appointment.getGoogleEventId();

        Map response;

        if (googleEventId == null || googleEventId.isBlank()) {
            // Deterministic ID prevents duplicate events on retries.
            googleEventId = generateGoogleEventId(appointment.getId());
            event.put("id", googleEventId);

            response = restClient.post()
                    .uri(url)
                    .headers(headers -> headers.setBearerAuth(accessToken))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(event)
                    .retrieve()
                    .body(Map.class);
        } else {
            String encodedEventId = UriUtils.encodePathSegment(
                    googleEventId,
                    StandardCharsets.UTF_8
            );

            response = restClient.patch()
                    .uri(url + "/" + encodedEventId)
                    .headers(headers -> headers.setBearerAuth(accessToken))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(event)
                    .retrieve()
                    .body(Map.class);
        }

        if (response == null || response.get("id") == null) {
            throw new IllegalStateException(
                    "Google Calendar did not return an event ID"
            );
        }

        return response.get("id").toString();
    }

    private String generateGoogleEventId(UUID appointmentId) {
        byte[] bytes = java.nio.ByteBuffer.allocate(16)
                .putLong(appointmentId.getMostSignificantBits())
                .putLong(appointmentId.getLeastSignificantBits())
                .array();

        String alphabet = "0123456789abcdefghijklmnopqrstuv";
        StringBuilder result = new StringBuilder("sd");

        int buffer = 0;
        int bitsLeft = 0;

        for (byte b : bytes) {
            buffer = (buffer << 8) | (b & 0xff);
            bitsLeft += 8;

            while (bitsLeft >= 5) {
                bitsLeft -= 5;
                result.append(alphabet.charAt(
                        (buffer >> bitsLeft) & 31
                ));
            }
        }

        if (bitsLeft > 0) {
            result.append(alphabet.charAt(
                    (buffer << (5 - bitsLeft)) & 31
            ));
        }

        return result.toString();
    }

    /**
     * Deletes an event from Google Calendar.
     */
    public void deleteEvent(
            String googleEventId,
            GoogleCalendarConnection connection
    ) {
        if (googleEventId == null || googleEventId.isBlank()) {
            return;
        }

        String accessToken = getValidAccessToken(connection);

        String calendarId = UriUtils.encodePathSegment(
                connection.getCalendarId(),
                StandardCharsets.UTF_8
        );

        String encodedEventId = UriUtils.encodePathSegment(
                googleEventId,
                StandardCharsets.UTF_8
        );

        String url = CALENDAR_API_URL
                + calendarId
                + "/events/"
                + encodedEventId;

        try {
            restClient.delete()
                    .uri(url)
                    .headers(headers -> headers.setBearerAuth(accessToken))
                    .retrieve()
                    .toBodilessEntity();

        } catch (HttpClientErrorException.NotFound ignored) {
            // Event is already absent. Treat deletion as successful.
        }
    }

    /**
     * Returns a valid access token.
     * Refreshes it when it is expired or about to expire.
     */
    private String getValidAccessToken(
            GoogleCalendarConnection connection
    ) {
        Instant now = Instant.now();

        if (connection.getTokenExpiresAt() != null
                && connection.getTokenExpiresAt().isAfter(now.plusSeconds(60))) {
            return encryptionService.decrypt(
                    connection.getAccessTokenEncrypted()
            );
        }

        return refreshAccessToken(connection);
    }

    /**
     * Refreshes Google's access token using the stored refresh token.
     */
    private String refreshAccessToken(
            GoogleCalendarConnection connection
    ) {
        String refreshToken = encryptionService.decrypt(
                connection.getRefreshTokenEncrypted()
        );

        if (refreshToken == null || refreshToken.isBlank()) {
            throw new IllegalStateException(
                    "Google refresh token is missing. Reconnect Google Calendar."
            );
        }

        MultiValueMap<String, String> request =
                new LinkedMultiValueMap<>();

        request.add("client_id", clientId);
        request.add("client_secret", clientSecret);
        request.add("refresh_token", refreshToken);
        request.add("grant_type", "refresh_token");

        Map response = restClient.post()
                .uri(TOKEN_URL)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(request)
                .retrieve()
                .body(Map.class);

        if (response == null || response.get("access_token") == null) {
            throw new IllegalStateException(
                    "Google did not return a refreshed access token"
            );
        }

        String newAccessToken = response.get("access_token").toString();

        connection.setAccessTokenEncrypted(
                encryptionService.encrypt(newAccessToken)
        );

        Object expiresIn = response.get("expires_in");

        if (expiresIn != null) {
            long expiresInSeconds = Long.parseLong(expiresIn.toString());

            connection.setTokenExpiresAt(
                    Instant.now().plusSeconds(expiresInSeconds)
            );
        }

        Object newRefreshToken = response.get("refresh_token");

        if (newRefreshToken != null) {
            connection.setRefreshTokenEncrypted(
                    encryptionService.encrypt(newRefreshToken.toString())
            );
        }

        connectionRepository.save(connection);

        return newAccessToken;
    }

    /**
     * Builds the event payload expected by Google Calendar API.
     */
    private Map<String, Object> buildEvent(Appointment appointment) {
        LocalDateTime start = LocalDateTime.of(
                appointment.getDate(),
                appointment.getStartTime()
        );

        LocalDateTime end = LocalDateTime.of(
                appointment.getDate(),
                appointment.getEndTime()
        );

        String startDateTime = start
                .atZone(calendarTimeZone)
                .format(GOOGLE_DATE_TIME_FORMATTER);

        String endDateTime = end
                .atZone(calendarTimeZone)
                .format(GOOGLE_DATE_TIME_FORMATTER);

        String serviceName = appointment.getService() != null
                ? appointment.getService().getServiceName()
                : "Appointment";

        String clientName = appointment.getClient() != null
                ? appointment.getClient().getName()
                : null;

        String summary = clientName == null || clientName.isBlank()
                ? serviceName
                : serviceName + " — " + clientName.trim();

        Map<String, Object> startData = Map.of(
                "dateTime", startDateTime,
                "timeZone", calendarTimeZone.getId()
        );

        Map<String, Object> endData = Map.of(
                "dateTime", endDateTime,
                "timeZone", calendarTimeZone.getId()
        );

        Map<String, Object> event = new LinkedHashMap<>();

        event.put("summary", summary);
        event.put("start", startData);
        event.put("end", endData);

        StringBuilder description = new StringBuilder();
        description.append("SessionDesk appointment");
        description.append("\nAppointment ID: ")
                .append(appointment.getId());

        if (appointment.getNote() != null
                && !appointment.getNote().isBlank()) {
            description.append("\n\nNote: ")
                    .append(appointment.getNote());
        }

        event.put("description", description.toString());

        return event;
    }
    public List<Map<String, Object>> listEvents(
            GoogleCalendarConnection connection,
            Instant from,
            Instant to
    ) {
        String accessToken = getValidAccessToken(connection);

        String calendarId = UriUtils.encodePathSegment(
                connection.getCalendarId(),
                StandardCharsets.UTF_8
        );

        String url = CALENDAR_API_URL + calendarId + "/events";

        List<Map<String, Object>> events = new ArrayList<>();
        String pageToken = null;

        do {
            StringBuilder requestUrl = new StringBuilder(url)
                    .append("?singleEvents=true")
                    .append("&showDeleted=false")
                    .append("&maxResults=2500")
                    .append("&timeMin=")
                    .append(UriUtils.encodeQueryParam(
                            from.toString(),
                            StandardCharsets.UTF_8
                    ))
                    .append("&timeMax=")
                    .append(UriUtils.encodeQueryParam(
                            to.toString(),
                            StandardCharsets.UTF_8
                    ));

            if (pageToken != null && !pageToken.isBlank()) {
                requestUrl.append("&pageToken=")
                        .append(UriUtils.encodeQueryParam(
                                pageToken,
                                StandardCharsets.UTF_8
                        ));
            }

            Map response = restClient.get()
                    .uri(URI.create(requestUrl.toString()))
                    .headers(headers -> headers.setBearerAuth(accessToken))
                    .retrieve()
                    .body(Map.class);

            if (response == null) {
                break;
            }

            Object rawItems = response.get("items");

            if (rawItems instanceof List<?> items) {
                for (Object item : items) {
                    if (item instanceof Map<?, ?> itemMap) {
                        Map<String, Object> event = new LinkedHashMap<>();

                        itemMap.forEach((key, value) -> {
                            if (key instanceof String stringKey) {
                                event.put(stringKey, value);
                            }
                        });

                        events.add(event);
                    }
                }
            }

            Object rawPageToken = response.get("nextPageToken");
            pageToken = rawPageToken == null
                    ? null
                    : rawPageToken.toString();

        } while (pageToken != null && !pageToken.isBlank());

        return events;
    }
}