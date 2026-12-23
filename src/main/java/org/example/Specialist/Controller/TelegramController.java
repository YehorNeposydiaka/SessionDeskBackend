package org.example.Specialist.Controller;

import org.example.Specialist.Service.TelegramLinkService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.Principal;
import java.util.List;

@RestController
@RequestMapping("/api/telegram")
public class TelegramController {
    private final TelegramLinkService service;
    private final byte[] apiKey;

    public TelegramController(TelegramLinkService service,
                              @Value("${bot.api-key}") String apiKey) {
        this.service = service;
        this.apiKey = apiKey.getBytes(StandardCharsets.UTF_8);
    }

    public record LinkResponse(String url) {}
    public record ConfirmRequest(String token, Long chatId) {}

    public record StatusResponse(boolean connected) {}

    @GetMapping("/status")
    public StatusResponse status(Principal principal) {
        return new StatusResponse(service.isConnected(principal.getName()));
    }

    @DeleteMapping("/link")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void disconnect(Principal principal) {
        service.disconnect(principal.getName());
    }

    @PostMapping("/link")
    public LinkResponse link(Principal principal) {
        return new LinkResponse(service.createLink(principal.getName()));
    }

    @PostMapping("/confirm")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void confirm(@RequestHeader("X-Bot-Key") String key,
                        @RequestBody ConfirmRequest request) {
        if (!MessageDigest.isEqual(apiKey, key.getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        service.confirm(request.token(), request.chatId());
    }

    @GetMapping("/appointments/today")
    public List<TelegramLinkService.DayItem> today(@RequestHeader("X-Bot-Key") String key,
                                                   @RequestParam Long chatId) {
        if (!MessageDigest.isEqual(apiKey, key.getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        return service.today(chatId);
    }
}
