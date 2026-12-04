package com.expensetracker.service;

import java.time.LocalDate;

import com.expensetracker.dto.request.TransactionRequest;
import com.expensetracker.dto.response.TransactionResponse;
import com.expensetracker.dto.response.TransactionTotalsResponse;
import com.expensetracker.enums.TransactionType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface TransactionService {
    TransactionResponse createTransaction(TransactionRequest request);

    TransactionResponse getTransaction(Long id);

    // All filters are optional (null = no filter)
    Page<TransactionResponse> getMyTransactions(
            TransactionType type,
            LocalDate startDate,
            LocalDate endDate,
            Long categoryId,
            String keyword,
            Pageable pageable);
    // Income/expense totals for the same filters as getMyTransactions
    TransactionTotalsResponse getMyTotals(
            TransactionType type,
            LocalDate startDate,
            LocalDate endDate,
            Long categoryId,
            String keyword);

    TransactionResponse updateTransaction(Long id, TransactionRequest request);

    void deleteTransaction(Long id);
}
