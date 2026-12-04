package com.expensetracker.service.impl;

import static com.expensetracker.support.TestData.category;
import static com.expensetracker.support.TestData.transaction;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import com.expensetracker.dto.request.TransactionRequest;
import com.expensetracker.dto.response.TransactionResponse;
import com.expensetracker.entity.Category;
import com.expensetracker.entity.Transaction;
import com.expensetracker.entity.User;
import com.expensetracker.enums.TransactionType;
import com.expensetracker.exception.CategoryNotFoundException;
import com.expensetracker.exception.TransactionNotFoundException;
import com.expensetracker.repository.CategoryRepository;
import com.expensetracker.repository.TransactionRepository;
import com.expensetracker.repository.UserRepository;
import com.expensetracker.support.TestData;

@ExtendWith(MockitoExtension.class)
class TransactionServiceImplTest {

    @Mock
    private TransactionRepository transactionRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private CategoryRepository categoryRepository;

    @InjectMocks
    private TransactionServiceImpl transactionService;

    private User user;
    private Category food;

    @BeforeEach
    void setUp() {
        TestData.logIn();
        user = TestData.user();
        food = category(5, "Food", user);
        // lenient: some tests fail before the service looks the user up
        lenient().when(userRepository.findByEmail(TestData.EMAIL)).thenReturn(Optional.of(user));
    }

    @AfterEach
    void tearDown() {
        TestData.logOut();
    }

    private TransactionRequest request(Long categoryId) {
        TransactionRequest request = new TransactionRequest();
        request.setTitle("Groceries");
        request.setAmount(new BigDecimal("450.75"));
        request.setType(TransactionType.EXPENSE);
        request.setTransactionDate(LocalDate.of(2026, 11, 3));
        request.setDescription("Weekly shop");
        request.setCategoryId(categoryId);
        return request;
    }

    // ---------- create ----------

    @Test
    void createSavesTransactionForCurrentUserAndCategory() {
        when(categoryRepository.findByIdAndUser(5L, user)).thenReturn(Optional.of(food));
        when(transactionRepository.save(any(Transaction.class))).thenAnswer(inv -> {
            Transaction t = inv.getArgument(0);
            t.setId(99L);
            return t;
        });

        TransactionResponse response = transactionService.createTransaction(request(5L));

        ArgumentCaptor<Transaction> saved = ArgumentCaptor.forClass(Transaction.class);
        verify(transactionRepository).save(saved.capture());
        assertThat(saved.getValue().getUser()).isSameAs(user);
        assertThat(saved.getValue().getCategory()).isSameAs(food);
        assertThat(saved.getValue().getAmount()).isEqualByComparingTo("450.75");

        assertThat(response.getId()).isEqualTo(99L);
        assertThat(response.getType()).isEqualTo("EXPENSE");
        assertThat(response.getCategoryName()).isEqualTo("Food");
    }

    @Test
    void createRejectsCategoryThatIsNotTheUsersOwn() {
        when(categoryRepository.findByIdAndUser(77L, user)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> transactionService.createTransaction(request(77L)))
                .isInstanceOf(CategoryNotFoundException.class);
        verify(transactionRepository, never()).save(any());
    }

    // ---------- read ----------

    @Test
    void getTransactionReturnsUsersTransaction() {
        when(transactionRepository.findByIdAndUser(10L, user)).thenReturn(Optional.of(
                transaction(10, "Salary", TransactionType.INCOME, "60000", LocalDate.of(2026, 12, 1), food, user)));

        TransactionResponse response = transactionService.getTransaction(10L);

        assertThat(response.getTitle()).isEqualTo("Salary");
        assertThat(response.getType()).isEqualTo("INCOME");
    }

    @Test
    void getTransactionOfAnotherUserIsNotFound() {
        when(transactionRepository.findByIdAndUser(10L, user)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> transactionService.getTransaction(10L))
                .isInstanceOf(TransactionNotFoundException.class);
    }

    @Test
    void transactionWithoutCategoryMapsToUncategorized() {
        when(transactionRepository.findByIdAndUser(11L, user)).thenReturn(Optional.of(
                transaction(11, "Old", TransactionType.EXPENSE, "5", LocalDate.of(2026, 1, 1), null, user)));

        TransactionResponse response = transactionService.getTransaction(11L);

        assertThat(response.getCategoryId()).isNull();
        assertThat(response.getCategoryName()).isEqualTo("Uncategorized");
    }

    // ---------- search ----------

    @Test
    void searchPassesFiltersAndTrimsKeyword() {
        PageRequest page = PageRequest.of(0, 10);
        LocalDate from = LocalDate.of(2026, 11, 1);
        LocalDate to = LocalDate.of(2026, 11, 30);
        when(transactionRepository.searchTransactions(user, TransactionType.EXPENSE, from, to, 5L, "lunch", page))
                .thenReturn(new PageImpl<>(List.of(
                        transaction(1, "Lunch", TransactionType.EXPENSE, "120", from, food, user)), page, 1));

        Page<TransactionResponse> result = transactionService.getMyTransactions(
                TransactionType.EXPENSE, from, to, 5L, "  lunch  ", page);

        assertThat(result.getTotalElements()).isEqualTo(1);
        assertThat(result.getContent().get(0).getTitle()).isEqualTo("Lunch");
    }

    @Test
    void blankKeywordMeansNoKeywordFilter() {
        PageRequest page = PageRequest.of(0, 10);
        when(transactionRepository.searchTransactions(eq(user), isNull(), isNull(), isNull(), isNull(), isNull(), eq(page)))
                .thenReturn(Page.empty(page));

        assertThat(transactionService.getMyTransactions(null, null, null, null, "   ", page)).isEmpty();
    }

    @Test
    void searchRejectsStartDateAfterEndDate() {
        assertThatThrownBy(() -> transactionService.getMyTransactions(
                null, LocalDate.of(2026, 12, 5), LocalDate.of(2026, 11, 1), null, null, PageRequest.of(0, 10)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Start date");
    }

    @Test
    void totalsSplitIncomeAndExpenseForTheSameFilters() {
        List<Object[]> rows = new java.util.ArrayList<>();
        rows.add(new Object[]{TransactionType.INCOME, new BigDecimal("88000")});
        rows.add(new Object[]{TransactionType.EXPENSE, new BigDecimal("27449.75")});
        when(transactionRepository.sumByTypeForFilters(user, null, null, null, 5L, "rent")).thenReturn(rows);

        var totals = transactionService.getMyTotals(null, null, null, 5L, " rent ");

        assertThat(totals.getIncome()).isEqualByComparingTo("88000");
        assertThat(totals.getExpense()).isEqualByComparingTo("27449.75");
        assertThat(totals.getNet()).isEqualByComparingTo("60550.25");
    }

    @Test
    void totalsAreZeroWhenNothingMatches() {
        when(transactionRepository.sumByTypeForFilters(user, null, null, null, null, null)).thenReturn(List.of());

        var totals = transactionService.getMyTotals(null, null, null, null, "");

        assertThat(totals.getIncome()).isEqualByComparingTo("0");
        assertThat(totals.getExpense()).isEqualByComparingTo("0");
        assertThat(totals.getNet()).isEqualByComparingTo("0");
    }

    // ---------- update ----------

    @Test
    void updateChangesAllEditableFields() {
        Category salary = category(6, "Salary", user);
        Transaction existing = transaction(10, "Old title", TransactionType.EXPENSE, "1", LocalDate.of(2026, 1, 1), food, user);
        when(categoryRepository.findByIdAndUser(6L, user)).thenReturn(Optional.of(salary));
        when(transactionRepository.findByIdAndUser(10L, user)).thenReturn(Optional.of(existing));
        when(transactionRepository.save(existing)).thenReturn(existing);

        TransactionRequest request = request(6L);
        request.setTitle("Bonus");
        request.setType(TransactionType.INCOME);
        request.setAmount(new BigDecimal("2500"));

        TransactionResponse response = transactionService.updateTransaction(10L, request);

        assertThat(existing.getTitle()).isEqualTo("Bonus");
        assertThat(existing.getType()).isEqualTo(TransactionType.INCOME);
        assertThat(existing.getAmount()).isEqualByComparingTo("2500");
        assertThat(existing.getCategory()).isSameAs(salary);
        assertThat(response.getCategoryName()).isEqualTo("Salary");
    }

    @Test
    void updateOfMissingTransactionIsNotFound() {
        when(categoryRepository.findByIdAndUser(5L, user)).thenReturn(Optional.of(food));
        when(transactionRepository.findByIdAndUser(10L, user)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> transactionService.updateTransaction(10L, request(5L)))
                .isInstanceOf(TransactionNotFoundException.class);
        verify(transactionRepository, never()).save(any());
    }

    // ---------- delete ----------

    @Test
    void deleteRemovesUsersTransaction() {
        Transaction existing = transaction(10, "x", TransactionType.EXPENSE, "1", LocalDate.now(), food, user);
        when(transactionRepository.findByIdAndUser(10L, user)).thenReturn(Optional.of(existing));

        transactionService.deleteTransaction(10L);

        verify(transactionRepository).delete(existing);
    }

    @Test
    void deleteOfMissingTransactionIsNotFound() {
        when(transactionRepository.findByIdAndUser(10L, user)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> transactionService.deleteTransaction(10L))
                .isInstanceOf(TransactionNotFoundException.class);
        verify(transactionRepository, never()).delete(any());
    }
}
