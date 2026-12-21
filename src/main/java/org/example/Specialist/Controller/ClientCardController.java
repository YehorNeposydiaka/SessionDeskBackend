package org.example.Specialist.Controller;

import jakarta.validation.Valid;
import org.example.Security.UserPrincipal;
import org.example.Specialist.DTO.ClientCardResponse;
import org.example.Specialist.DTO.ClientCardTemplateResponse;
import org.example.Specialist.DTO.SaveClientCardRequest;
import org.example.Specialist.DTO.SaveClientCardTemplateRequest;
import org.example.Specialist.Entity.ClientCard;
import org.example.Specialist.Entity.ClientCardTemplate;
import org.example.Specialist.Service.ClientCardService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api")
public class ClientCardController {

    private final ClientCardService clientCardService;

    public ClientCardController(ClientCardService clientCardService) {
        this.clientCardService = clientCardService;
    }

    @GetMapping("/specialist/client-card-template")
    public ResponseEntity<ClientCardTemplateResponse> getTemplate(
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return clientCardService.getTemplate(principal.getId())
                .map(this::toTemplateResponse)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PutMapping("/specialist/client-card-template")
    public ResponseEntity<ClientCardTemplateResponse> saveTemplate(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody SaveClientCardTemplateRequest request
    ) {
        ClientCardTemplate template = clientCardService.saveTemplate(
                principal.getId(),
                request.templateDefinition()
        );

        return ResponseEntity.ok(toTemplateResponse(template));
    }

    @GetMapping("/clients/{clientId}/card")
    public ResponseEntity<ClientCardResponse> getClientCard(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID clientId
    ) {
        ClientCard card = clientCardService.getClientCard(
                principal.getId(),
                clientId
        );

        ClientCardTemplate template = clientCardService
                .getTemplate(principal.getId())
                .orElseThrow(() -> new IllegalStateException(
                        "Client card template was not found"
                ));

        return ResponseEntity.ok(toClientCardResponse(card, template, clientId));
    }

    @PutMapping("/clients/{clientId}/card")
    public ResponseEntity<ClientCardResponse> saveClientCard(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable UUID clientId,
            @Valid @RequestBody SaveClientCardRequest request
    ) {
        ClientCard card = clientCardService.saveClientCard(
                principal.getId(),
                clientId,
                request.answers()
        );

        ClientCardTemplate template = clientCardService
                .getTemplate(principal.getId())
                .orElseThrow(() -> new IllegalStateException(
                        "Client card template was not found"
                ));

        return ResponseEntity.ok(toClientCardResponse(card, template, clientId));
    }

    private ClientCardTemplateResponse toTemplateResponse(
            ClientCardTemplate template
    ) {
        return new ClientCardTemplateResponse(
                template.getId(),
                template.getTemplateVersion(),
                template.getTemplateDefinition()
        );
    }

    private ClientCardResponse toClientCardResponse(
            ClientCard card,
            ClientCardTemplate template,
            UUID clientId
    ) {
        return new ClientCardResponse(
                clientId,
                card.getTemplateVersion(),
                template.getTemplateDefinition(),
                card.getAnswers()
        );
    }
}