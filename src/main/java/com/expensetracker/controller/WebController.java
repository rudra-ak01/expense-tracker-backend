package com.expensetracker.controller;

import com.expensetracker.dto.request.RegisterRequest;
import com.expensetracker.exception.ResourceAlreadyExistsException;
import com.expensetracker.service.DashboardService;
import com.expensetracker.service.UserService;
import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class WebController {

   private final UserService userService;
   private final DashboardService dashboardService;

    public WebController(UserService userService, DashboardService dashboardService) {
        this.userService = userService;
        this.dashboardService = dashboardService;
    }

    @GetMapping("/")
    public String home() {
        return "redirect:/dashboard";
    }

    @GetMapping("/dashboard")
    public String dashboard(Model model) {

    model.addAttribute("activePage", "dashboard");

        java.time.LocalDate today = java.time.LocalDate.now();
        java.time.YearMonth month = java.time.YearMonth.from(today);
        model.addAttribute("today", today);
        model.addAttribute("monthStart", month.atDay(1));
        model.addAttribute("monthEnd", month.atEndOfMonth());
        model.addAttribute("monthName",
                month.getMonth().getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH));
        model.addAttribute(
            "dashboard",
            dashboardService.getDashboardData()
    );
    return "dashboard";
}

    // Transactions, Categories and Profile pages live in
    // TransactionPageController, CategoryPageController and ProfilePageController.

    @GetMapping("/login")
    public String login() {
        return "auth/login";
    }

    // Display registration page
    @GetMapping("/register")
    public String registerPage(Model model) {
        model.addAttribute("registerRequest", new RegisterRequest());
        return "auth/register";
    }

    // Process registration form
    @PostMapping("/register")
    public String registerUser(
            @Valid @ModelAttribute("registerRequest") RegisterRequest request,
            BindingResult result,
            @RequestParam String confirmPassword,
            Model model,
            RedirectAttributes redirectAttributes) {

        // Check whether passwords match
        if (!request.getPassword().equals(confirmPassword)) {
            result.rejectValue(
                    "password",
                    "password.mismatch",
                    "Passwords do not match"
            );
        }

        // Return form if validation fails
        if (result.hasErrors()) {
            return "auth/register";
        }

        try {
            userService.registerUser(request);

            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    "Registration successful! Please sign in."
            );

            return "redirect:/login";

        } catch (ResourceAlreadyExistsException ex) {
            result.rejectValue("email", "email.exists", ex.getMessage());
            return "auth/register";
        }
    }
}