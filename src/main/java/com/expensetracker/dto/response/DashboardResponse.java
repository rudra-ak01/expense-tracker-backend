package com.expensetracker.dto.response;

import lombok.*;

import java.math.BigDecimal;
import java.util.List;

@Getter
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class DashboardResponse {
    private BigDecimal monthlyIncome;
    private BigDecimal monthlyExpenses;
    private BigDecimal balance;
    private String currency;
    private List<TransactionResponse> recentTransactions;
    private List<MonthlySummaryResponse> monthlySummary;

    // Last month's totals, for "vs last month" comparisons
    private BigDecimal previousMonthIncome;
    private BigDecimal previousMonthExpenses;

    // Biggest expense categories this month (largest first, at most 5)
    private List<CategorySpendingResponse> topCategories;

    // Percentage change vs last month, or null when last month was zero
    public Integer getIncomeChangePercent() {
        return percentChange(monthlyIncome, previousMonthIncome);
    }

    public Integer getExpensesChangePercent() {
        return percentChange(monthlyExpenses, previousMonthExpenses);
    }

    // Share of this month's income that was not spent (can be negative), or null without income
    public Integer getSavingsRatePercent() {
        if (monthlyIncome == null || balance == null || monthlyIncome.signum() <= 0) {
            return null;
        }
        return balance.multiply(BigDecimal.valueOf(100))
                .divide(monthlyIncome, 0, java.math.RoundingMode.HALF_UP)
                .intValue();
    }

    public BigDecimal getPreviousMonthBalance() {
        if (previousMonthIncome == null || previousMonthExpenses == null) {
            return null;
        }
        return previousMonthIncome.subtract(previousMonthExpenses);
    }

    private static Integer percentChange(BigDecimal current, BigDecimal previous) {
        if (current == null || previous == null || previous.signum() == 0) {
            return null;
        }
        return current.subtract(previous)
                .multiply(BigDecimal.valueOf(100))
                .divide(previous, 0, java.math.RoundingMode.HALF_UP)
                .intValue();
    }
}
