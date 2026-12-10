package org.example.Analytics.DTO;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record SummaryResponse(
    LocalDate from,
    LocalDate to,
    long newClients,
    long totalClients,
    long activeClients,
    long completedAppointments,
    BigDecimal income,
    List<IncomePointResponse> incomePoints
){}