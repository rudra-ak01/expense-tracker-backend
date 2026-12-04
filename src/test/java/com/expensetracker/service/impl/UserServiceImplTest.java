package com.expensetracker.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import com.expensetracker.dto.request.ChangePasswordRequest;
import com.expensetracker.dto.request.ProfileUpdateRequest;
import com.expensetracker.entity.User;
import com.expensetracker.exception.InvalidCredentialsException;
import com.expensetracker.repository.UserRepository;
import com.expensetracker.service.JwtService;
import com.expensetracker.support.TestData;

class UserServiceImplTest {

    // Low cost factor keeps BCrypt fast in tests
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);

    private UserRepository userRepository;
    private UserServiceImpl userService;
    private User user;

    @BeforeEach
    void setUp() {
        TestData.logIn();
        userRepository = mock(UserRepository.class);
        userService = new UserServiceImpl(userRepository, passwordEncoder, mock(JwtService.class));

        user = TestData.user();
        user.setPassword(passwordEncoder.encode("OldPass@123"));
        when(userRepository.findByEmail(TestData.EMAIL)).thenReturn(Optional.of(user));
    }

    @AfterEach
    void tearDown() {
        TestData.logOut();
    }

    // ---------- profile form ----------

    @Test
    void profileFormIsPrefilledFromTheUser() {
        user.setCity("Pune");
        user.setDateOfBirth(LocalDate.of(1995, 4, 12));
        user.setMonthlyIncome(new BigDecimal("75000"));

        ProfileUpdateRequest form = userService.getProfileForm();

        assertThat(form.getUsername()).isEqualTo("Asha Verma");
        assertThat(form.getCity()).isEqualTo("Pune");
        assertThat(form.getDateOfBirth()).isEqualTo(LocalDate.of(1995, 4, 12));
        assertThat(form.getMonthlyIncome()).isEqualByComparingTo("75000");
        assertThat(form.getPreferredCurrency()).isEqualTo("INR");
    }

    @Test
    void profileFormDefaultsBlankCurrencyToInr() {
        user.setPreferredCurrency(" ");

        assertThat(userService.getProfileForm().getPreferredCurrency()).isEqualTo("INR");
    }

    // ---------- profile update ----------

    @Test
    void updateProfileSavesTrimmedValuesAndUppercasesCurrency() {
        ProfileUpdateRequest form = new ProfileUpdateRequest();
        form.setUsername("  Asha V  ");
        form.setCity(" Mumbai ");
        form.setAddress("   ");          // blank -> cleared
        form.setPhoneNumber("");          // blank -> cleared
        form.setPreferredCurrency("usd");
        form.setMonthlyIncome(new BigDecimal("80000"));
        user.setAddress("Old address");
        user.setPhoneNumber("111");

        userService.updateProfile(form);

        verify(userRepository).save(user);
        assertThat(user.getUsername()).isEqualTo("Asha V");
        assertThat(user.getCity()).isEqualTo("Mumbai");
        assertThat(user.getAddress()).isNull();
        assertThat(user.getPhoneNumber()).isNull();
        assertThat(user.getPreferredCurrency()).isEqualTo("USD");
        assertThat(user.getMonthlyIncome()).isEqualByComparingTo("80000");
        assertThat(user.getEmail()).as("email is not editable").isEqualTo(TestData.EMAIL);
    }

    // ---------- password ----------

    @Test
    void changePasswordStoresNewEncodedPassword() {
        ChangePasswordRequest request = new ChangePasswordRequest();
        request.setCurrentPassword("OldPass@123");
        request.setNewPassword("NewPass@456");
        request.setConfirmPassword("NewPass@456");

        userService.changePassword(request);

        verify(userRepository).save(user);
        assertThat(user.getPassword()).isNotEqualTo("NewPass@456");
        assertThat(passwordEncoder.matches("NewPass@456", user.getPassword())).isTrue();
        assertThat(passwordEncoder.matches("OldPass@123", user.getPassword())).isFalse();
    }

    @Test
    void changePasswordRejectsWrongCurrentPassword() {
        String before = user.getPassword();
        ChangePasswordRequest request = new ChangePasswordRequest();
        request.setCurrentPassword("wrong");
        request.setNewPassword("NewPass@456");
        request.setConfirmPassword("NewPass@456");

        assertThatThrownBy(() -> userService.changePassword(request))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Current password is incorrect");

        assertThat(user.getPassword()).isEqualTo(before);
        verify(userRepository, never()).save(any());
    }
}
