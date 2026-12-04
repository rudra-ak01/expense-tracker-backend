package com.expensetracker.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.BindingResult;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

import com.expensetracker.dto.request.TransactionRequest;
import com.expensetracker.dto.response.TransactionResponse;
import com.expensetracker.enums.TransactionType;
import com.expensetracker.exception.CategoryNotFoundException;
import com.expensetracker.exception.TransactionNotFoundException;
import com.expensetracker.service.CategoryService;
import com.expensetracker.service.TransactionService;

@ExtendWith(MockitoExtension.class)
class TransactionPageControllerTest {

    @Mock
    private TransactionService transactionService;

    @Mock
    private CategoryService categoryService;

    @InjectMocks
    private TransactionPageController controller;

    private final ExtendedModelMap model = new ExtendedModelMap();
    private final RedirectAttributesModelMap redirect = new RedirectAttributesModelMap();

    private static TransactionRequest validForm() {
        TransactionRequest form = new TransactionRequest();
        form.setTitle("Groceries");
        form.setAmount(new BigDecimal("450"));
        form.setType(TransactionType.EXPENSE);
        form.setTransactionDate(LocalDate.of(2026, 11, 3));
        form.setCategoryId(5L);
        return form;
    }

    // ---------- list ----------

    @Test
    void listRequestsTenNewestFirstAndIsUnfilteredByDefault() {
        when(transactionService.getMyTransactions(any(), any(), any(), any(), any(), any()))
                .thenReturn(Page.empty());
        when(categoryService.getMyCategories()).thenReturn(List.of());

        String view = controller.list(null, null, null, null, null, 0, model);

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(transactionService).getMyTransactions(
                isNull(), isNull(), isNull(), isNull(), isNull(), pageable.capture());

        assertThat(view).isEqualTo("transactions/list");
        assertThat(pageable.getValue().getPageSize()).isEqualTo(10);
        assertThat(pageable.getValue().getSort().getOrderFor("transactionDate").getDirection())
                .isEqualTo(Sort.Direction.DESC);
        assertThat(model.get("filtered")).isEqualTo(false);
    }

    @Test
    void listPassesFiltersAndMarksResultAsFiltered() {
        LocalDate from = LocalDate.of(2026, 11, 1);
        LocalDate to = LocalDate.of(2026, 11, 30);
        when(transactionService.getMyTransactions(eq(TransactionType.INCOME), eq(from), eq(to), eq(5L), eq("pay"), any()))
                .thenReturn(Page.empty());

        controller.list(TransactionType.INCOME, from, to, 5L, "pay", 2, model);

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(transactionService).getMyTransactions(
                eq(TransactionType.INCOME), eq(from), eq(to), eq(5L), eq("pay"), pageable.capture());
        assertThat(pageable.getValue().getPageNumber()).isEqualTo(2);
        assertThat(model.get("filtered")).isEqualTo(true);
    }

    @Test
    void listWithStartAfterEndShowsErrorAndIgnoresDates() {
        when(transactionService.getMyTransactions(any(), any(), any(), any(), any(), any()))
                .thenReturn(Page.empty());

        controller.list(null, LocalDate.of(2026, 12, 5), LocalDate.of(2026, 11, 1), null, null, 0, model);

        verify(transactionService).getMyTransactions(isNull(), isNull(), isNull(), isNull(), isNull(), any());
        assertThat(model.get("errorMessage")).asString().contains("start date");
        assertThat(model.get("startDate")).isNull();
    }

    @Test
    void negativePageNumberIsTreatedAsFirstPage() {
        when(transactionService.getMyTransactions(any(), any(), any(), any(), any(), any()))
                .thenReturn(Page.empty());

        controller.list(null, null, null, null, null, -3, model);

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(transactionService).getMyTransactions(any(), any(), any(), any(), any(), pageable.capture());
        assertThat(pageable.getValue().getPageNumber()).isZero();
    }

    // ---------- add / edit ----------

    @Test
    void newFormDefaultsToTodaysExpense() {
        String view = controller.newForm(null, model);

        TransactionRequest form = (TransactionRequest) model.get("transactionForm");
        assertThat(view).isEqualTo("transactions/form");
        assertThat(form.getType()).isEqualTo(TransactionType.EXPENSE);
        assertThat(form.getTransactionDate()).isEqualTo(LocalDate.now());
        assertThat(model.get("editingId")).isNull();
    }

    @Test
    void createSavesAndRedirectsWithSuccess() {
        TransactionRequest form = validForm();

        String view = controller.create(form, new BeanPropertyBindingResult(form, "transactionForm"), model, redirect);

        assertThat(view).isEqualTo("redirect:/transactions");
        verify(transactionService).createTransaction(form);
        assertThat(redirect.getFlashAttributes().get("successMessage")).isEqualTo("Transaction added.");
    }

    @Test
    void createWithValidationErrorsRedisplaysForm() {
        TransactionRequest form = validForm();
        BindingResult result = new BeanPropertyBindingResult(form, "transactionForm");
        result.rejectValue("title", "NotBlank", "Title is required");

        String view = controller.create(form, result, model, redirect);

        assertThat(view).isEqualTo("transactions/form");
        verify(transactionService, never()).createTransaction(any());
    }

    @Test
    void createWithSomeoneElsesCategoryShowsCategoryError() {
        TransactionRequest form = validForm();
        BindingResult result = new BeanPropertyBindingResult(form, "transactionForm");
        when(transactionService.createTransaction(form)).thenThrow(new CategoryNotFoundException("Category not found"));

        String view = controller.create(form, result, model, redirect);

        assertThat(view).isEqualTo("transactions/form");
        assertThat(result.getFieldError("categoryId").getDefaultMessage())
                .isEqualTo("Please choose one of your categories");
    }

    @Test
    void editFormIsPrefilledFromTheTransaction() {
        when(transactionService.getTransaction(10L)).thenReturn(TransactionResponse.builder()
                .id(10L).title("Salary").amount(new BigDecimal("60000")).type("INCOME")
                .transactionDate(LocalDate.of(2026, 12, 1)).categoryId(6L).build());

        String view = controller.editForm(10L, model, redirect);

        TransactionRequest form = (TransactionRequest) model.get("transactionForm");
        assertThat(view).isEqualTo("transactions/form");
        assertThat(model.get("editingId")).isEqualTo(10L);
        assertThat(form.getTitle()).isEqualTo("Salary");
        assertThat(form.getType()).isEqualTo(TransactionType.INCOME);
        assertThat(form.getCategoryId()).isEqualTo(6L);
    }

    @Test
    void editingMissingTransactionRedirectsWithError() {
        when(transactionService.getTransaction(10L)).thenThrow(new TransactionNotFoundException("Transaction not found"));

        String view = controller.editForm(10L, model, redirect);

        assertThat(view).isEqualTo("redirect:/transactions");
        assertThat(redirect.getFlashAttributes()).containsKey("errorMessage");
    }

    @Test
    void updateSavesAndRedirects() {
        TransactionRequest form = validForm();

        String view = controller.update(10L, form, new BeanPropertyBindingResult(form, "transactionForm"), model, redirect);

        assertThat(view).isEqualTo("redirect:/transactions");
        verify(transactionService).updateTransaction(10L, form);
    }

    // ---------- delete ----------

    @Test
    void deleteShowsSuccess() {
        String view = controller.delete(10L, redirect);

        assertThat(view).isEqualTo("redirect:/transactions");
        verify(transactionService).deleteTransaction(10L);
        assertThat(redirect.getFlashAttributes().get("successMessage")).isEqualTo("Transaction deleted.");
    }

    @Test
    void deleteOfMissingTransactionShowsError() {
        doThrow(new TransactionNotFoundException("missing")).when(transactionService).deleteTransaction(10L);

        String view = controller.delete(10L, redirect);

        assertThat(view).isEqualTo("redirect:/transactions");
        assertThat(redirect.getFlashAttributes()).containsKey("errorMessage");
    }
}
