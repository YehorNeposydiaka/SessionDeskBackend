package org.example.Analytics.DTO;

import java.math.BigDecimal;
import java.time.LocalDate;

public record FinanceResponse (
        LocalDate from,
        LocalDate to,
        long completedAppointments,
        long plannedAppointments,
        long canceledAppointments,
        long completedNotPaidAppointments,
        BigDecimal income,
        BigDecimal expectedIncome
){}