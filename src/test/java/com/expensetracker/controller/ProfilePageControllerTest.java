package com.expensetracker.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.BindingResult;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

import com.expensetracker.dto.request.ChangePasswordRequest;
import com.expensetracker.dto.request.ProfileUpdateRequest;
import com.expensetracker.dto.response.ProfileResponse;
import com.expensetracker.exception.InvalidCredentialsException;
import com.expensetracker.security.UserSessionManager;
import com.expensetracker.service.UserService;

@ExtendWith(MockitoExtension.class)
class ProfilePageControllerTest {

    @Mock
    private UserService userService;

    @Mock
    private UserSessionManager sessionManager;

    @InjectMocks
    private ProfilePageController controller;

    private final ExtendedModelMap model = new ExtendedModelMap();
    private final RedirectAttributesModelMap redirect = new RedirectAttributesModelMap();
    private final MockHttpServletRequest request = new MockHttpServletRequest();

    private static ChangePasswordRequest passwords(String current, String next, String confirm) {
        ChangePasswordRequest request = new ChangePasswordRequest();
        request.setCurrentPassword(current);
        request.setNewPassword(next);
        request.setConfirmPassword(confirm);
        return request;
    }

    private void stubPageData() {
        when(userService.getProfile()).thenReturn(
                ProfileResponse.builder().id(1L).name("Asha").email("user@example.com").role("USER").build());
    }

    @Test
    void profilePageHasBothForms() {
        stubPageData();
        when(userService.getProfileForm()).thenReturn(new ProfileUpdateRequest());

        String view = controller.profile(model);

        assertThat(view).isEqualTo("profile");
        assertThat(model).containsKeys("profileForm", "passwordForm", "account");
    }

    @Test
    void updateProfileSavesAndRedirects() {
        ProfileUpdateRequest form = new ProfileUpdateRequest();

        String view = controller.updateProfile(form, new BeanPropertyBindingResult(form, "profileForm"), model, redirect);

        assertThat(view).isEqualTo("redirect:/profile");
        verify(userService).updateProfile(form);
        assertThat(redirect.getFlashAttributes().get("successMessage")).isEqualTo("Profile updated.");
    }

    @Test
    void updateProfileWithErrorsRedisplaysPageWithoutSaving() {
        stubPageData();
        ProfileUpdateRequest form = new ProfileUpdateRequest();
        BindingResult result = new BeanPropertyBindingResult(form, "profileForm");
        result.rejectValue("username", "NotBlank", "Full name is required");

        String view = controller.updateProfile(form, result, model, redirect);

        assertThat(view).isEqualTo("profile");
        assertThat(model.get("profileForm")).isSameAs(form);
        verify(userService, never()).updateProfile(any());
    }

    @Test
    void changePasswordSucceeds() {
        ChangePasswordRequest form = passwords("OldPass@123", "NewPass@456", "NewPass@456");

        String view = controller.changePassword(form, new BeanPropertyBindingResult(form, "passwordForm"), model, redirect, request);

        assertThat(view).isEqualTo("redirect:/profile");
        verify(userService).changePassword(form);
        verify(sessionManager).endOtherSessionsAndRotate(request);
        assertThat(redirect.getFlashAttributes().get("successMessage"))
                .isEqualTo("Password changed. You've been signed out on all other devices.");
    }

    @Test
    void mismatchedConfirmationIsRejectedBeforeCallingTheService() {
        stubPageData();
        ChangePasswordRequest form = passwords("OldPass@123", "NewPass@456", "Different@789");
        BindingResult result = new BeanPropertyBindingResult(form, "passwordForm");

        String view = controller.changePassword(form, result, model, redirect, request);

        assertThat(view).isEqualTo("profile");
        assertThat(result.getFieldError("confirmPassword").getDefaultMessage()).isEqualTo("Passwords do not match");
        verify(userService, never()).changePassword(any());
        verify(sessionManager, never()).endOtherSessionsAndRotate(any());
    }

    @Test
    void wrongCurrentPasswordIsShownOnThatField() {
        stubPageData();
        ChangePasswordRequest form = passwords("wrong", "NewPass@456", "NewPass@456");
        BindingResult result = new BeanPropertyBindingResult(form, "passwordForm");
        doThrow(new InvalidCredentialsException("Current password is incorrect"))
                .when(userService).changePassword(form);

        String view = controller.changePassword(form, result, model, redirect, request);

        assertThat(view).isEqualTo("profile");
        assertThat(result.getFieldError("currentPassword").getDefaultMessage())
                .isEqualTo("Current password is incorrect");
    }

    @Test
    void passwordsAreNeverSentBackToTheBrowser() {
        stubPageData();
        ChangePasswordRequest form = passwords("OldPass@123", "NewPass@456", "Different@789");

        controller.changePassword(form, new BeanPropertyBindingResult(form, "passwordForm"), model, redirect, request);

        ChangePasswordRequest shown = (ChangePasswordRequest) model.get("passwordForm");
        assertThat(shown.getCurrentPassword()).isNull();
        assertThat(shown.getNewPassword()).isNull();
        assertThat(shown.getConfirmPassword()).isNull();
    }
}
