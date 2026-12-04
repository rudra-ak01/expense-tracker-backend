package com.expensetracker.dto.response;

import lombok.*;

import java.math.BigDecimal;

@Getter
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class MonthlySummaryResponse {
    // Short label shown on the chart axis, e.g. "Dec 2026"
    private String month;
    private BigDecimal income;
    private BigDecimal expense;
}
