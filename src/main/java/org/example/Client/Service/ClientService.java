package org.example.Client.Service;

import org.example.Appointment.Entity.ClientStatus;
import org.example.Appointment.Entity.SpecialistClient;
import org.example.Appointment.Repository.SpecialistClientRepository;
import org.example.Client.DTO.UpdateClientRequest;
import org.example.Common.Exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.example.Client.DTO.ClientResponse;
import org.example.Client.DTO.CreateClientRequest;
import org.example.Client.Entity.Client;
import org.example.Client.Repository.ClientRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class ClientService {

    private final ClientRepository clientRepository;
    private final SpecialistClientRepository specialistClientRepository;

    public ClientService(ClientRepository clientRepository,
                         SpecialistClientRepository specialistClientRepository) {
        this.clientRepository = clientRepository;
        this.specialistClientRepository = specialistClientRepository;
    }

    @Transactional(readOnly = true)
    public boolean emailExists(String email) {
        return clientRepository.existsByEmailIgnoreCase(normalizeEmail(email));
    }

    @Transactional(readOnly = true)
    public UUID getIdByEmail(String email) {
        return clientRepository.findByEmailIgnoreCase(email).get().getId();
    }

    @Transactional
    public ClientResponse createClient(CreateClientRequest request) {
        String email = normalizeEmail(request.email());

        if (clientRepository.existsByEmailIgnoreCase(email)) {
            throw new IllegalArgumentException("Client with this email already exists");
        }

        Client client = Client.builder()
                .email(email)
                .name(request.name())
                .nickname(request.nickname())
                .build();

        return toClientResponse(clientRepository.save(client), ClientStatus.ACTIVE);
    }

    @Transactional
    public ClientResponse updateClientBySpecialist(UpdateClientRequest request, UUID specialistId, UUID clientId){
        Client client = clientRepository.findById(clientId)
                .orElseThrow(() -> new ApiException("Client not found", HttpStatus.NOT_FOUND));
        SpecialistClient specialistClient = specialistClientRepository.findBySpecialist_IdAndClient_Id(specialistId, clientId)
                .orElseThrow(() -> new ApiException("Specialist can only edit own clients", HttpStatus.NOT_FOUND));
        if(request.name() != null) client.setName(request.name());
        if(request.nickname() != null) client.setNickname(request.nickname());

        clientRepository.save(client);
        return toClientResponse(client, specialistClient.getStatus());
    }

    @Transactional(readOnly = true)
    public List<ClientResponse> getAllSpecialistClients(UUID specialistId){
        List<SpecialistClient> clients = specialistClientRepository.findAllBySpecialist_Id(specialistId);

        return clients.stream()
                .map(sc -> toClientResponse(sc.getClient(), sc.getStatus()))
                .toList();
    }
    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private ClientResponse toClientResponse(Client client, ClientStatus status) {
        return new ClientResponse(
                client.getId(),
                client.getEmail(),
                client.getName(),
                client.getNickname(),
                status
        );
    }
}
