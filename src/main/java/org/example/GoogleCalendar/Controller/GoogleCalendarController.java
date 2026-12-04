
package org.example.GoogleCalendar.Controller;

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

    public GoogleCalendarController(
            GoogleOAuthService googleOAuthService
    ) {
        this.googleOAuthService = googleOAuthService;
    }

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

    @GetMapping("/callback")
    public RedirectView callback(
            @RequestParam(required = false) String code,
            @RequestParam(required = false) String state,
            @RequestParam(required = false) String error
    ) {
        if (error != null) {
            return new RedirectView(
                    "http://localhost:5173/settings?googleCalendar=error"
            );
        }

        if (code == null || state == null) {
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
