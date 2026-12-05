
package org.example.GoogleCalendar.Service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class GoogleCalendarSyncScheduler {

    private final GoogleCalendarSyncService syncService;

    public GoogleCalendarSyncScheduler(
            GoogleCalendarSyncService syncService
    ) {
        this.syncService = syncService;
    }

    @Scheduled(fixedDelay = 5000)
    public void processGoogleCalendarQueue() {
        syncService.processPendingTasks();
    }
}
