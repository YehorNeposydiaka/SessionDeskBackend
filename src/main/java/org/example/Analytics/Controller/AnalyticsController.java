package org.example.Analytics.Controller;

import org.example.Analytics.DTO.FinanceResponse;
import org.example.Analytics.DTO.SummaryResponse;
import org.example.Analytics.Service.AnalyticsService;
import org.example.Security.UserPrincipal;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/appointments/stat")

public class AnalyticsController {
    private final AnalyticsService analyticsService;

    public AnalyticsController(AnalyticsService analyticsService){this.analyticsService = analyticsService;}

    @GetMapping("/summary")
    public ResponseEntity<SummaryResponse> getSummary(@AuthenticationPrincipal UserPrincipal principal,
                                      @RequestParam("from")
                                      @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                                      LocalDate from,
                                      @RequestParam("to")
                                          @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                                          LocalDate to){
        SummaryResponse response = analyticsService.getSummary(principal.getId(), from, to);
        return ResponseEntity.status(HttpStatus.OK).body(response);
    }

    @GetMapping("/finances")
    public ResponseEntity<FinanceResponse> getFinanceReport(@AuthenticationPrincipal UserPrincipal principal,
                                                      @RequestParam("from")
                                                      @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                                                      LocalDate from,
                                                      @RequestParam("to")
                                                      @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                                                      LocalDate to){
        FinanceResponse response = analyticsService.getFinanceReport(principal.getId(), from, to);
        return ResponseEntity.status(HttpStatus.OK).body(response);
    }
}
