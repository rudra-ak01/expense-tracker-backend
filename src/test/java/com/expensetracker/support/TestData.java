package com.expensetracker.support;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import com.expensetracker.entity.Category;
import com.expensetracker.entity.Transaction;
import com.expensetracker.entity.User;
import com.expensetracker.enums.Role;
import com.expensetracker.enums.TransactionType;

// Shared builders and helpers for unit tests.
public final class TestData {

    public static final String EMAIL = "user@example.com";

    private TestData() {
    }

    // Pretend EMAIL is logged in (services read the user from the SecurityContext)
    public static void logIn() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        EMAIL, null, List.of(new SimpleGrantedAuthority("ROLE_USER"))));
    }

    public static void logOut() {
        SecurityContextHolder.clearContext();
    }

    public static User user() {
        return User.builder()
                .id(1L)
                .username("Asha Verma")
                .email(EMAIL)
                .password("encoded")
                .role(Role.USER)
                .preferredCurrency("INR")
                .build();
    }

    public static Category category(long id, String name, User owner) {
        return Category.builder().id(id).name(name).user(owner).build();
    }

    public static Transaction transaction(long id, String title, TransactionType type, String amount,
                                          LocalDate date, Category category, User owner) {
        return Transaction.builder()
                .id(id)
                .title(title)
                .type(type)
                .amount(new BigDecimal(amount))
                .transactionDate(date)
                .category(category)
                .user(owner)
                .build();
    }
}
