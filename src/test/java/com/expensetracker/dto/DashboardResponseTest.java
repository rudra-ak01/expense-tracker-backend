package com.expensetracker.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

import com.expensetracker.dto.response.DashboardResponse;

// The derived values the dashboard cards show ("▲ 12% vs last month", savings rate).
class DashboardResponseTest {

    private static DashboardResponse dashboard(String income, String expenses, String prevIncome, String prevExpenses) {
        BigDecimal in = new BigDecimal(income);
        BigDecimal out = new BigDecimal(expenses);
        return DashboardResponse.builder()
                .monthlyIncome(in)
                .monthlyExpenses(out)
                .balance(in.subtract(out))
                .previousMonthIncome(prevIncome == null ? null : new BigDecimal(prevIncome))
                .previousMonthExpenses(prevExpenses == null ? null : new BigDecimal(prevExpenses))
                .build();
    }

    @Test
    void percentChangeIsRoundedAgainstLastMonth() {
        DashboardResponse d = dashboard("110", "75", "100", "100");

        assertThat(d.getIncomeChangePercent()).isEqualTo(10);
        assertThat(d.getExpensesChangePercent()).isEqualTo(-25);
    }

    @Test
    void percentChangeIsNullWhenLastMonthWasZeroOrMissing() {
        assertThat(dashboard("500", "200", "0", "0").getIncomeChangePercent()).isNull();
        assertThat(dashboard("500", "200", null, null).getExpensesChangePercent()).isNull();
    }

    @Test
    void savingsRateIsShareOfIncomeNotSpent() {
        assertThat(dashboard("88000", "27449.75", null, null).getSavingsRatePercent()).isEqualTo(69);
    }

    @Test
    void savingsRateIsNegativeWhenOverspending() {
        assertThat(dashboard("1000", "1500", null, null).getSavingsRatePercent()).isEqualTo(-50);
    }

    @Test
    void savingsRateIsNullWithoutIncome() {
        assertThat(dashboard("0", "300", null, null).getSavingsRatePercent()).isNull();
    }

    @Test
    void previousMonthBalanceIsIncomeMinusExpenses() {
        assertThat(dashboard("0", "0", "90000", "40000").getPreviousMonthBalance()).isEqualByComparingTo("50000");
        assertThat(dashboard("0", "0", null, null).getPreviousMonthBalance()).isNull();
    }
}
