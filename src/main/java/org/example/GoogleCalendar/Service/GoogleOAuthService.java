
package org.example.GoogleCalendar.Service;

import org.example.GoogleCalendar.Entity.GoogleCalendarConnection;
import org.example.GoogleCalendar.Repository.GoogleCalendarConnectionRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Service
public class GoogleOAuthService {

    private final GoogleCalendarConnectionRepository connectionRepository;
    private final GoogleOAuthStateService stateService;
    private final GoogleTokenEncryptionService encryptionService;
    private final RestClient restClient;

    private final String clientId;
    private final String clientSecret;
    private final String redirectUri;
    private final String frontendRedirectUri;
    private final String scope;

    public GoogleOAuthService(
            GoogleCalendarConnectionRepository connectionRepository,
            GoogleOAuthStateService stateService,
            GoogleTokenEncryptionService encryptionService,
            RestClient.Builder restClientBuilder,
            @Value("${app.google.client-id}") String clientId,
            @Value("${app.google.client-secret}") String clientSecret,
            @Value("${app.google.redirect-uri}") String redirectUri,
            @Value("${app.google.frontend-redirect-uri}") String frontendRedirectUri,
            @Value("${app.google.scope}") String scope
    ) {
        this.connectionRepository = connectionRepository;
        this.stateService = stateService;
        this.encryptionService = encryptionService;
        this.restClient = restClientBuilder.build();

        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.redirectUri = redirectUri;
        this.frontendRedirectUri = frontendRedirectUri;
        this.scope = scope;
    }

    public String createAuthorizationUrl(UUID specialistId) {

        String state = stateService.createState(specialistId);

        return "https://accounts.google.com/o/oauth2/v2/auth"
                + "?client_id=" + encode(clientId)
                + "&redirect_uri=" + encode(redirectUri)
                + "&response_type=code"
                + "&scope=" + encode(scope)
                + "&state=" + encode(state)
                + "&access_type=offline"
                + "&prompt=consent"
                + "&include_granted_scopes=true";
    }

    public String handleCallback(String code, String state) {

        UUID specialistId = stateService.consumeState(state);

        Map<String, Object> tokens = exchangeCode(code);

        String accessToken = (String) tokens.get("access_token");
        String refreshToken = (String) tokens.get("refresh_token");

        if (refreshToken == null || refreshToken.isBlank()) {
            boolean alreadyConnected =
                    connectionRepository.existsBySpecialistId(specialistId);

            if (!alreadyConnected) {
                throw new IllegalStateException(
                        "Google did not return a refresh token. Reconnect with consent."
                );
            }
        }

        long expiresIn = ((Number) tokens.get("expires_in")).longValue();

        String googleEmail = getGoogleEmail(accessToken);

        GoogleCalendarConnection connection =
                connectionRepository.findBySpecialistId(specialistId)
                        .orElseGet(() ->
                                GoogleCalendarConnection.builder()
                                        .specialistId(specialistId)
                                        .calendarId("primary")
                                        .build()
                        );

        connection.setGoogleEmail(googleEmail);
        connection.setAccessTokenEncrypted(
                encryptionService.encrypt(accessToken)
        );

        // Google может не вернуть refresh_token при повторной авторизации.
        // В таком случае сохраняем ранее полученный токен.
        if (refreshToken != null && !refreshToken.isBlank()) {
            connection.setRefreshTokenEncrypted(
                    encryptionService.encrypt(refreshToken)
            );
        }

        connection.setTokenExpiresAt(
                Instant.now().plusSeconds(expiresIn)
        );

        connectionRepository.save(connection);

        return frontendRedirectUri + "?googleCalendar=connected";
    }

    private Map<String, Object> exchangeCode(String code) {

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();

        form.add("code", code);
        form.add("client_id", clientId);
        form.add("client_secret", clientSecret);
        form.add("redirect_uri", redirectUri);
        form.add("grant_type", "authorization_code");

        return restClient.post()
                .uri("https://oauth2.googleapis.com/token")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(Map.class);
    }

    private String getGoogleEmail(String accessToken) {

        Map<String, Object> userInfo = restClient.get()
                .uri("https://www.googleapis.com/oauth2/v2/userinfo")
                .headers(headers ->
                        headers.setBearerAuth(accessToken)
                )
                .retrieve()
                .body(Map.class);

        if (userInfo == null || userInfo.get("email") == null) {
            throw new IllegalStateException(
                    "Could not retrieve Google account email"
            );
        }

        return (String) userInfo.get("email");
    }

    private String encode(String value) {
        return java.net.URLEncoder.encode(
                value,
                java.nio.charset.StandardCharsets.UTF_8
        );
    }
}
