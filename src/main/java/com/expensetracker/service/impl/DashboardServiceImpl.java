package com.expensetracker.service.impl;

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
import com.expensetracker.service.DashboardService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DashboardServiceImpl implements DashboardService {
    private final TransactionRepository transactionRepository;
    private final UserRepository userRepository;

    private User getCurrentUser() {

        String email = SecurityContextHolder
                .getContext()
                .getAuthentication()
                .getName();

        return userRepository.findByEmail(email)
                .orElseThrow(() ->
                        new UserNotFoundException("User not found"));
    }


    @Override
    public DashboardResponse getDashboardData() {

        // 1. Identify the logged-in user
        User currentUser = getCurrentUser();

        // 2. Get the current month's date range
        YearMonth currentMonth = YearMonth.now();

        LocalDate startDate = currentMonth.atDay(1);
        LocalDate endDate = currentMonth.atEndOfMonth();

        // 3. Calculate monthly income
        BigDecimal income = transactionRepository.calculateMonthlyTotal(
                currentUser,
                TransactionType.INCOME,
                startDate,
                endDate
        );

        // 4. Calculate monthly expenses
        BigDecimal expenses = transactionRepository.calculateMonthlyTotal(
                currentUser,
                TransactionType.EXPENSE,
                startDate,
                endDate
        );

        // 5. Calculate remaining balance
        BigDecimal balance = income.subtract(expenses);

        // Last month's totals for the "vs last month" comparison
        YearMonth previousMonth = currentMonth.minusMonths(1);
        BigDecimal previousIncome = transactionRepository.calculateMonthlyTotal(
                currentUser, TransactionType.INCOME,
                previousMonth.atDay(1), previousMonth.atEndOfMonth());
        BigDecimal previousExpenses = transactionRepository.calculateMonthlyTotal(
                currentUser, TransactionType.EXPENSE,
                previousMonth.atDay(1), previousMonth.atEndOfMonth());

        // 6. Fetch five most recent transactions
        Page<Transaction> recentPage = transactionRepository.findByUser(
                currentUser,
                PageRequest.of(
                        0,
                        5,
                        Sort.by(
                                Sort.Order.desc("transactionDate"),
                                Sort.Order.desc("id")
                        )
                )
        );

        // 7. Convert entities into response DTOs
        List<TransactionResponse> recentTransactions =
                recentPage.getContent()
                        .stream()
                        .map(this::mapToResponse)
                        .toList();

        // 8. Return dashboard data
        return DashboardResponse.builder()
                .monthlyIncome(income)
                .monthlyExpenses(expenses)
                .balance(balance)
                .currency(
                        currentUser.getPreferredCurrency() == null
                                || currentUser.getPreferredCurrency().isBlank()
                                ? "INR"
                                : currentUser.getPreferredCurrency())
                .recentTransactions(recentTransactions)
                .monthlySummary(buildMonthlySummary(currentUser, currentMonth, 6))
                .previousMonthIncome(previousIncome)
                .previousMonthExpenses(previousExpenses)
                .topCategories(buildTopCategories(currentUser, startDate, endDate, expenses, 5))
                .build();
    }

    // Largest expense categories in the period, with each one's share of total spending.
    private List<CategorySpendingResponse> buildTopCategories(
            User user, LocalDate startDate, LocalDate endDate, BigDecimal totalExpenses, int limit) {

        List<Object[]> rows = transactionRepository.calculateCategoryTotalsBetween(
                user, TransactionType.EXPENSE, startDate, endDate);

        List<CategorySpendingResponse> result = new ArrayList<>();
        for (Object[] row : rows) {
            if (result.size() == limit) {
                break;
            }
            BigDecimal total = (BigDecimal) row[2];
            int share = totalExpenses == null || totalExpenses.signum() == 0
                    ? 0
                    : total.multiply(BigDecimal.valueOf(100))
                            .divide(totalExpenses, 0, RoundingMode.HALF_UP)
                            .intValue();

            result.add(CategorySpendingResponse.builder()
                    .categoryId((Long) row[0])
                    .categoryName(row[1] != null ? (String) row[1] : "Uncategorized")
                    .total(total)
                    .sharePercent(share)
                    .build());
        }
        return result;
    }

    // Income and expense totals for the last `months` months (oldest first),
    // with zero for months that have no transactions.
    private List<MonthlySummaryResponse> buildMonthlySummary(
            User user, YearMonth currentMonth, int months) {

        YearMonth firstMonth = currentMonth.minusMonths(months - 1);

        Map<YearMonth, BigDecimal> incomeByMonth = new HashMap<>();
        Map<YearMonth, BigDecimal> expenseByMonth = new HashMap<>();

        List<Object[]> rows = transactionRepository.calculateMonthlyTotalsByType(
                user,
                firstMonth.atDay(1),
                currentMonth.atEndOfMonth()
        );

        for (Object[] row : rows) {
            YearMonth month = YearMonth.of(
                    ((Number) row[0]).intValue(),
                    ((Number) row[1]).intValue()
            );
            TransactionType type = (TransactionType) row[2];
            BigDecimal total = (BigDecimal) row[3];

            if (type == TransactionType.INCOME) {
                incomeByMonth.put(month, total);
            } else if (type == TransactionType.EXPENSE) {
                expenseByMonth.put(month, total);
            }
        }

        DateTimeFormatter labelFormat = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH);
        List<MonthlySummaryResponse> summary = new ArrayList<>();

        for (int i = 0; i < months; i++) {
            YearMonth month = firstMonth.plusMonths(i);
            summary.add(MonthlySummaryResponse.builder()
                    .month(month.format(labelFormat))
                    .income(incomeByMonth.getOrDefault(month, BigDecimal.ZERO))
                    .expense(expenseByMonth.getOrDefault(month, BigDecimal.ZERO))
                    .build());
        }

        return summary;
    }

    private TransactionResponse mapToResponse(Transaction transaction) {
        return TransactionResponse.builder()
                .id(transaction.getId())
                .title(transaction.getTitle())
                .amount(transaction.getAmount())
                .type(transaction.getType().name())
                .description(transaction.getDescription())
                .categoryId(transaction.getCategory() != null ? transaction.getCategory().getId() : null)
                .categoryName(transaction.getCategory() != null ? transaction.getCategory().getName() : "Uncategorized")
                .transactionDate(transaction.getTransactionDate())
                .build();
    }
}