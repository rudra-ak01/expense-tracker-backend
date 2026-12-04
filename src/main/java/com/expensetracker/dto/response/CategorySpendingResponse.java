package com.expensetracker.dto.response;

import lombok.*;

import java.math.BigDecimal;

// Spending in one category over a period, e.g. for "Top spending this month".
@Getter
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class CategorySpendingResponse {
    private Long categoryId;          // null for uncategorized transactions
    private String categoryName;
    private BigDecimal total;
    private int sharePercent;         // share of the period's total spending, 0-100
}
