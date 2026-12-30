package org.example.Client.Service;

import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import org.example.Client.Repository.ClientRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class ClientScheduler {

    private final ClientService clientService;

    public ClientScheduler(ClientService clientService) {this.clientService = clientService;}

    @Scheduled(cron = "0 0 3 * * *")
    public void checkInactiveClient(){
        //Edit argument value to specialist setting
        clientService.checkInactiveClient(30);
    }
}
