package com.expensetracker.controller;

import com.expensetracker.entity.User;
import com.expensetracker.repository.UserRepository;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

// Adds the logged-in user's display details to every Thymeleaf page
// (used by the shared top bar and for formatting amounts).
@ControllerAdvice(assignableTypes = {
        WebController.class,
        TransactionPageController.class,
        CategoryPageController.class,
        ProfilePageController.class
})
public class WebModelAdvice {

    private final UserRepository userRepository;

    public WebModelAdvice(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @ModelAttribute
    public void addCurrentUser(Model model) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();

        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            return;
        }

        userRepository.findByEmail(auth.getName()).ifPresent(user -> {
            String name = user.getUsername() == null || user.getUsername().isBlank()
                    ? user.getEmail()
                    : user.getUsername().trim();

            model.addAttribute("currentUserName", name);
            model.addAttribute("currentUserFirstName", name.split("\\s+")[0]);
            model.addAttribute("currentUserInitial", name.substring(0, 1).toUpperCase());
            model.addAttribute("currency", currencyOf(user));
        });
    }

    private String currencyOf(User user) {
        String currency = user.getPreferredCurrency();
        return currency == null || currency.isBlank() ? "INR" : currency;
    }
}
