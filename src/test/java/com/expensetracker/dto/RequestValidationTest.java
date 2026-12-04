package com.expensetracker.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.expensetracker.dto.request.CategoryRequest;
import com.expensetracker.dto.request.ChangePasswordRequest;
import com.expensetracker.dto.request.ProfileUpdateRequest;
import com.expensetracker.dto.request.TransactionRequest;
import com.expensetracker.enums.TransactionType;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

// Checks the bean-validation rules on the form/request DTOs.
class RequestValidationTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void setUp() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void tearDown() {
        factory.close();
    }

    private static Set<String> invalidFields(Object bean) {
        return validator.validate(bean).stream()
                .map(ConstraintViolation::getPropertyPath)
                .map(Object::toString)
                .collect(Collectors.toSet());
    }

    // ---------- TransactionRequest ----------

    private static TransactionRequest validTransaction() {
        TransactionRequest request = new TransactionRequest();
        request.setTitle("Groceries");
        request.setAmount(new BigDecimal("10.50"));
        request.setType(TransactionType.EXPENSE);
        request.setTransactionDate(LocalDate.of(2026, 11, 3));
        request.setCategoryId(1L);
        return request;
    }

    @Test
    void validTransactionPasses() {
        assertThat(invalidFields(validTransaction())).isEmpty();
    }

    @Test
    void transactionRequiresTitleAmountTypeDateAndCategory() {
        assertThat(invalidFields(new TransactionRequest()))
                .containsExactlyInAnyOrder("title", "amount", "type", "transactionDate", "categoryId");
    }

    @Test
    void transactionAmountMustBePositive() {
        TransactionRequest zero = validTransaction();
        zero.setAmount(BigDecimal.ZERO);
        TransactionRequest negative = validTransaction();
        negative.setAmount(new BigDecimal("-5"));

        assertThat(invalidFields(zero)).containsExactly("amount");
        assertThat(invalidFields(negative)).containsExactly("amount");
    }

    @Test
    void transactionTitleIsLimitedTo100Characters() {
        TransactionRequest request = validTransaction();
        request.setTitle("x".repeat(101));

        assertThat(invalidFields(request)).containsExactly("title");
    }

    // ---------- CategoryRequest ----------

    @Test
    void categoryNameIsRequiredAndLimitedTo50Characters() {
        assertThat(invalidFields(CategoryRequest.builder().name("  ").build())).containsExactly("name");
        assertThat(invalidFields(CategoryRequest.builder().name("x".repeat(51)).build())).containsExactly("name");
        assertThat(invalidFields(CategoryRequest.builder().name("Food").build())).isEmpty();
    }

    // ---------- ProfileUpdateRequest ----------

    private static ProfileUpdateRequest validProfile() {
        ProfileUpdateRequest profile = new ProfileUpdateRequest();
        profile.setUsername("Asha Verma");
        profile.setPreferredCurrency("INR");
        return profile;
    }

    @Test
    void validProfilePasses() {
        assertThat(invalidFields(validProfile())).isEmpty();
    }

    @Test
    void profileRejectsBadValues() {
        ProfileUpdateRequest profile = validProfile();
        profile.setUsername("");
        profile.setDateOfBirth(LocalDate.now().plusDays(1));
        profile.setMonthlyIncome(new BigDecimal("-1"));
        profile.setPreferredCurrency("RUPEES");

        assertThat(invalidFields(profile))
                .containsExactlyInAnyOrder("username", "dateOfBirth", "monthlyIncome", "preferredCurrency");
    }

    // ---------- ChangePasswordRequest ----------

    @Test
    void newPasswordMustBeAtLeastEightCharacters() {
        ChangePasswordRequest request = new ChangePasswordRequest();
        request.setCurrentPassword("OldPass@123");
        request.setNewPassword("short");
        request.setConfirmPassword("short");

        assertThat(invalidFields(request)).containsExactly("newPassword");
    }

    @Test
    void allPasswordFieldsAreRequired() {
        assertThat(invalidFields(new ChangePasswordRequest()))
                .containsExactlyInAnyOrder("currentPassword", "newPassword", "confirmPassword");
    }
}
