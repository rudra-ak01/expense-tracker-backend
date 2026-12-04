package com.expensetracker.dto.request;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

// Editable profile details. Email is the login identity and is not editable here.
@Getter
@Setter
@NoArgsConstructor
public class ProfileUpdateRequest {

    @NotBlank(message = "Full name is required")
    @Size(max = 100, message = "Name cannot exceed 100 characters")
    private String username;

    @Size(max = 20, message = "Phone number cannot exceed 20 characters")
    private String phoneNumber;

    @Past(message = "Date of birth must be in the past")
    private LocalDate dateOfBirth;

    private String gender;

    @Size(max = 500, message = "Address cannot exceed 500 characters")
    private String address;

    private String city;

    private String state;

    private String country;

    private String postalCode;

    @NotBlank(message = "Currency is required")
    @Pattern(regexp = "^[A-Za-z]{3}$", message = "Currency must be a valid 3-letter code")
    private String preferredCurrency = "INR";

    private String occupation;

    @PositiveOrZero(message = "Monthly income cannot be negative")
    private BigDecimal monthlyIncome;
}
