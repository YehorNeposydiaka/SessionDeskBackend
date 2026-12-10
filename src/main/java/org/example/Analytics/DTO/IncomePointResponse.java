package org.example.Analytics.DTO;

import java.math.BigDecimal;
import java.time.LocalDate;

public record IncomePointResponse (
    LocalDate date,
    BigDecimal income
){}
