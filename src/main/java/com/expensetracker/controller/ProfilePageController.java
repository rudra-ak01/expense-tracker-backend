package com.expensetracker.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.expensetracker.dto.request.ChangePasswordRequest;
import com.expensetracker.dto.request.ProfileUpdateRequest;
import com.expensetracker.exception.InvalidCredentialsException;
import com.expensetracker.security.UserSessionManager;
import com.expensetracker.service.UserService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

// Browser page for viewing/editing the profile and changing the password.
@Controller
@RequestMapping("/profile")
public class ProfilePageController {

    private final UserService userService;
    private final UserSessionManager sessionManager;

    public ProfilePageController(UserService userService, UserSessionManager sessionManager) {
        this.userService = userService;
        this.sessionManager = sessionManager;
    }

    @GetMapping
    public String profile(Model model) {
        return showPage(model, userService.getProfileForm(), new ChangePasswordRequest());
    }

    @PostMapping
    public String updateProfile(@Valid @ModelAttribute("profileForm") ProfileUpdateRequest form,
                                BindingResult result,
                                Model model,
                                RedirectAttributes redirect) {
        if (result.hasErrors()) {
            return showPage(model, form, new ChangePasswordRequest());
        }
        userService.updateProfile(form);
        redirect.addFlashAttribute("successMessage", "Profile updated.");
        return "redirect:/profile";
    }

    @PostMapping("/password")
    public String changePassword(@Valid @ModelAttribute("passwordForm") ChangePasswordRequest form,
                                 BindingResult result,
                                 Model model,
                                 RedirectAttributes redirect,
                                 HttpServletRequest request) {
        if (form.getNewPassword() != null && !form.getNewPassword().equals(form.getConfirmPassword())) {
            result.rejectValue("confirmPassword", "password.mismatch", "Passwords do not match");
        }
        if (!result.hasErrors()) {
            try {
                userService.changePassword(form);
                // Sign out every other device and re-key this session, so a
                // stolen session cookie stops working
                sessionManager.endOtherSessionsAndRotate(request);
                redirect.addFlashAttribute("successMessage",
                        "Password changed. You've been signed out on all other devices.");
                return "redirect:/profile";
            } catch (InvalidCredentialsException ex) {
                result.rejectValue("currentPassword", "password.wrong", ex.getMessage());
            }
        }
        // Never send passwords back to the browser
        form.setCurrentPassword(null);
        form.setNewPassword(null);
        form.setConfirmPassword(null);
        return showPage(model, userService.getProfileForm(), form);
    }

    private String showPage(Model model, ProfileUpdateRequest profileForm, ChangePasswordRequest passwordForm) {
        model.addAttribute("activePage", "profile");
        model.addAttribute("account", userService.getProfile());
        model.addAttribute("profileForm", profileForm);
        model.addAttribute("passwordForm", passwordForm);
        return "profile";
    }
}
