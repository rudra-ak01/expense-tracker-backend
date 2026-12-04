package com.expensetracker.service.impl;

import static com.expensetracker.support.TestData.category;
import static com.expensetracker.support.TestData.transaction;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import com.expensetracker.dto.response.CategorySpendingResponse;
import com.expensetracker.dto.response.DashboardResponse;
import com.expensetracker.dto.response.MonthlySummaryResponse;
import com.expensetracker.dto.response.TransactionResponse;
import com.expensetracker.entity.Transaction;
import com.expensetracker.entity.User;
import com.expensetracker.enums.TransactionType;
import com.expensetracker.exception.UserNotFoundException;
import com.expensetracker.repository.TransactionRepository;
import com.expensetracker.repository.UserRepository;
import com.expensetracker.support.TestData;

@ExtendWith(MockitoExtension.class)
class DashboardServiceImplTest {

    @Mock
    private TransactionRepository transactionRepository;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private DashboardServiceImpl dashboardService;

    private User user;

    @BeforeEach
    void setUp() {
        TestData.logIn();
        user = TestData.user();
        // lenient: some tests fail before the service looks the user up
        lenient().when(userRepository.findByEmail(TestData.EMAIL)).thenReturn(Optional.of(user));
    }

    @AfterEach
    void tearDown() {
        TestData.logOut();
    }

    private void stubTotals(String income, String expense) {
        when(transactionRepository.calculateMonthlyTotal(eq(user), eq(TransactionType.INCOME), any(), any()))
                .thenReturn(new BigDecimal(income));
        when(transactionRepository.calculateMonthlyTotal(eq(user), eq(TransactionType.EXPENSE), any(), any()))
                .thenReturn(new BigDecimal(expense));
    }

    private void stubRecent(List<Transaction> recent) {
        when(transactionRepository.findByUser(eq(user), any(Pageable.class)))
                .thenReturn(new PageImpl<>(recent));
    }

    private void stubMonthlyRows(List<Object[]> rows) {
        when(transactionRepository.calculateMonthlyTotalsByType(eq(user), any(), any()))
                .thenReturn(rows);
    }

    @Test
    void balanceIsIncomeMinusExpenses() {
        stubTotals("50000.00", "18500.50");
        stubRecent(List.of());
        stubMonthlyRows(List.of());

        DashboardResponse dashboard = dashboardService.getDashboardData();

        assertThat(dashboard.getMonthlyIncome()).isEqualByComparingTo("50000.00");
        assertThat(dashboard.getMonthlyExpenses()).isEqualByComparingTo("18500.50");
        assertThat(dashboard.getBalance()).isEqualByComparingTo("31499.50");
    }

    @Test
    void recentTransactionWithoutCategoryShowsAsUncategorized() {
        // Regression test: a NULL category used to crash the dashboard with a NullPointerException
        stubTotals("0", "0");
        stubMonthlyRows(List.of());
        stubRecent(List.of(
                transaction(1, "Old entry", TransactionType.EXPENSE, "10", LocalDate.now(), null, user),
                transaction(2, "Groceries", TransactionType.EXPENSE, "20", LocalDate.now(),
                        category(5, "Food", user), user)));

        List<TransactionResponse> recent = dashboardService.getDashboardData().getRecentTransactions();

        assertThat(recent).hasSize(2);
        assertThat(recent.get(0).getCategoryName()).isEqualTo("Uncategorized");
        assertThat(recent.get(0).getCategoryId()).isNull();
        assertThat(recent.get(1).getCategoryName()).isEqualTo("Food");
        assertThat(recent.get(1).getCategoryId()).isEqualTo(5L);
    }

    @Test
    void blankCurrencyFallsBackToInr() {
        user.setPreferredCurrency("");
        stubTotals("0", "0");
        stubRecent(List.of());
        stubMonthlyRows(List.of());

        assertThat(dashboardService.getDashboardData().getCurrency()).isEqualTo("INR");
    }

    @Test
    void preferredCurrencyIsUsedWhenSet() {
        user.setPreferredCurrency("USD");
        stubTotals("0", "0");
        stubRecent(List.of());
        stubMonthlyRows(List.of());

        assertThat(dashboardService.getDashboardData().getCurrency()).isEqualTo("USD");
    }

    @Test
    void monthlySummaryCoversSixMonthsOldestFirstAndFillsGapsWithZero() {
        YearMonth now = YearMonth.now();
        YearMonth twoAgo = now.minusMonths(2);

        List<Object[]> rows = new ArrayList<>();
        rows.add(new Object[]{now.getYear(), now.getMonthValue(), TransactionType.INCOME, new BigDecimal("60000.00")});
        rows.add(new Object[]{now.getYear(), now.getMonthValue(), TransactionType.EXPENSE, new BigDecimal("12000.00")});
        rows.add(new Object[]{twoAgo.getYear(), twoAgo.getMonthValue(), TransactionType.EXPENSE, new BigDecimal("500.00")});

        stubTotals("0", "0");
        stubRecent(List.of());
        stubMonthlyRows(rows);

        List<MonthlySummaryResponse> summary = dashboardService.getDashboardData().getMonthlySummary();

        DateTimeFormatter label = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH);
        assertThat(summary).extracting(MonthlySummaryResponse::getMonth).containsExactly(
                now.minusMonths(5).format(label),
                now.minusMonths(4).format(label),
                now.minusMonths(3).format(label),
                now.minusMonths(2).format(label),
                now.minusMonths(1).format(label),
                now.format(label));

        MonthlySummaryResponse current = summary.get(5);
        assertThat(current.getIncome()).isEqualByComparingTo("60000.00");
        assertThat(current.getExpense()).isEqualByComparingTo("12000.00");

        MonthlySummaryResponse twoMonthsAgo = summary.get(3);
        assertThat(twoMonthsAgo.getIncome()).isEqualByComparingTo("0");
        assertThat(twoMonthsAgo.getExpense()).isEqualByComparingTo("500.00");

        MonthlySummaryResponse empty = summary.get(0);
        assertThat(empty.getIncome()).isEqualByComparingTo("0");
        assertThat(empty.getExpense()).isEqualByComparingTo("0");
    }

    @Test
    void monthlySummaryQueriesFromFirstDayOfOldestMonthToLastDayOfThisMonth() {
        YearMonth now = YearMonth.now();
        stubTotals("0", "0");
        stubRecent(List.of());
        when(transactionRepository.calculateMonthlyTotalsByType(
                user, now.minusMonths(5).atDay(1), now.atEndOfMonth()))
                .thenReturn(List.of());

        // Strict stubbing fails the test if the service queries any other range
        assertThat(dashboardService.getDashboardData().getMonthlySummary()).hasSize(6);
    }

    @Test
    void comparesWithLastMonthsTotals() {
        YearMonth previous = YearMonth.now().minusMonths(1);
        when(transactionRepository.calculateMonthlyTotal(eq(user), eq(TransactionType.INCOME), any(), any()))
                .thenReturn(new BigDecimal("110"));
        when(transactionRepository.calculateMonthlyTotal(eq(user), eq(TransactionType.EXPENSE), any(), any()))
                .thenReturn(new BigDecimal("50"));
        when(transactionRepository.calculateMonthlyTotal(
                user, TransactionType.INCOME, previous.atDay(1), previous.atEndOfMonth()))
                .thenReturn(new BigDecimal("100"));
        when(transactionRepository.calculateMonthlyTotal(
                user, TransactionType.EXPENSE, previous.atDay(1), previous.atEndOfMonth()))
                .thenReturn(new BigDecimal("100"));
        stubRecent(List.of());
        stubMonthlyRows(List.of());

        DashboardResponse dashboard = dashboardService.getDashboardData();

        assertThat(dashboard.getPreviousMonthIncome()).isEqualByComparingTo("100");
        assertThat(dashboard.getIncomeChangePercent()).isEqualTo(10);
        assertThat(dashboard.getExpensesChangePercent()).isEqualTo(-50);
    }

    @Test
    void topCategoriesShowShareOfSpendingLargestFirstAtMostFive() {
        stubTotals("0", "1000");
        stubRecent(List.of());
        stubMonthlyRows(List.of());
        List<Object[]> rows = new ArrayList<>();
        rows.add(new Object[]{1L, "Rent", new BigDecimal("600")});
        rows.add(new Object[]{null, null, new BigDecimal("150")});   // uncategorized
        rows.add(new Object[]{2L, "Food", new BigDecimal("100")});
        rows.add(new Object[]{3L, "Travel", new BigDecimal("80")});
        rows.add(new Object[]{4L, "Fun", new BigDecimal("50")});
        rows.add(new Object[]{5L, "Misc", new BigDecimal("20")});
        when(transactionRepository.calculateCategoryTotalsBetween(eq(user), eq(TransactionType.EXPENSE), any(), any()))
                .thenReturn(rows);

        List<CategorySpendingResponse> top = dashboardService.getDashboardData().getTopCategories();

        assertThat(top).hasSize(5);
        assertThat(top).extracting(CategorySpendingResponse::getCategoryName)
                .containsExactly("Rent", "Uncategorized", "Food", "Travel", "Fun");
        assertThat(top).extracting(CategorySpendingResponse::getSharePercent)
                .containsExactly(60, 15, 10, 8, 5);
        assertThat(top.get(1).getCategoryId()).isNull();
    }

    @Test
    void topCategoriesShareIsZeroWhenNothingWasSpent() {
        stubTotals("0", "0");
        stubRecent(List.of());
        stubMonthlyRows(List.of());
        List<Object[]> rows = new ArrayList<>();
        rows.add(new Object[]{1L, "Rent", BigDecimal.ZERO});
        when(transactionRepository.calculateCategoryTotalsBetween(eq(user), eq(TransactionType.EXPENSE), any(), any()))
                .thenReturn(rows);

        assertThat(dashboardService.getDashboardData().getTopCategories().get(0).getSharePercent()).isZero();
    }

    @Test
    void unknownUserIsRejected() {
        when(userRepository.findByEmail(TestData.EMAIL)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> dashboardService.getDashboardData())
                .isInstanceOf(UserNotFoundException.class);
    }
}
