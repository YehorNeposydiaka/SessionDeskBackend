
package org.example.GoogleCalendar.Controller;

import org.example.GoogleCalendar.Repository.GoogleCalendarConnectionRepository;
import org.example.GoogleCalendar.Service.GoogleOAuthService;
import org.example.Security.UserPrincipal;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.view.RedirectView;

import java.util.Map;

@RestController
@RequestMapping("/api/google-calendar")
public class GoogleCalendarController {

    private final GoogleOAuthService googleOAuthService;
    private final GoogleCalendarConnectionRepository connectionRepository;

    public GoogleCalendarController(
            GoogleOAuthService googleOAuthService,
            GoogleCalendarConnectionRepository connectionRepository
    ) {
        this.googleOAuthService = googleOAuthService;
        this.connectionRepository = connectionRepository;
    }

    /**
     * Создание ссылки для подключения Google Calendar.
     */
    @PostMapping("/connect")
    public ResponseEntity<Map<String, String>> connect(
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        String authorizationUrl =
                googleOAuthService.createAuthorizationUrl(
                        principal.getId()
                );

        return ResponseEntity.ok(
                Map.of("authorizationUrl", authorizationUrl)
        );
    }

    /**
     * Проверка статуса подключения Google Calendar.
     */
    @GetMapping("/status")
    public ResponseEntity<Map<String, Object>> status(
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return connectionRepository
                .findBySpecialistId(principal.getId())
                .map(connection -> ResponseEntity.ok(
                        Map.<String, Object>of(
                                "connected", true,
                                "googleEmail", connection.getGoogleEmail()
                        )
                ))
                .orElseGet(() -> ResponseEntity.ok(
                        Map.<String, Object>of(
                                "connected", false,
                                "googleEmail", ""
                        )
                ));
    }

    /**
     * Отключение Google Calendar.
     */
    @DeleteMapping("/disconnect")
    public ResponseEntity<Void> disconnect(
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        connectionRepository.deleteBySpecialistId(
                principal.getId()
        );

        return ResponseEntity.noContent().build();
    }

    /**
     * OAuth callback от Google.
     */
    @GetMapping("/callback")
    public RedirectView callback(
            @RequestParam(required = false) String code,
            @RequestParam(required = false) String state,
            @RequestParam(required = false) String error
    ) {
        if (error != null || code == null || state == null) {
            return new RedirectView(
                    "http://localhost:5173/settings?googleCalendar=error"
            );
        }

        try {
            String redirectUrl =
                    googleOAuthService.handleCallback(code, state);

            return new RedirectView(redirectUrl);

        } catch (Exception exception) {
            return new RedirectView(
                    "http://localhost:5173/settings?googleCalendar=error"
            );
        }
    }
}
