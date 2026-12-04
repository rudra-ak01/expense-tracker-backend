package com.expensetracker.dto.response;

import lombok.*;

import java.math.BigDecimal;

// Income, expense and net totals for a filtered set of transactions.
@Getter
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class TransactionTotalsResponse {
    private BigDecimal income;
    private BigDecimal expense;

    public BigDecimal getNet() {
        return income.subtract(expense);
    }
}
