package com.expensetracker.dto.response;

import lombok.*;

@Getter
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class CategoryResponse {
    private Long id;
    private String name;
    private String description;
    // Number of transactions using this category (a category in use cannot be deleted)
    private long transactionCount;
}
