package com.expensetracker.controller;

import java.time.LocalDate;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.expensetracker.dto.request.TransactionRequest;
import com.expensetracker.dto.response.TransactionResponse;
import com.expensetracker.enums.TransactionType;
import com.expensetracker.exception.CategoryNotFoundException;
import com.expensetracker.exception.TransactionNotFoundException;
import com.expensetracker.service.CategoryService;
import com.expensetracker.service.TransactionService;

import jakarta.validation.Valid;

// Browser pages for listing, adding, editing and deleting transactions.
@Controller
@RequestMapping("/transactions")
public class TransactionPageController {

    private static final int PAGE_SIZE = 10;

    private final TransactionService transactionService;
    private final CategoryService categoryService;

    public TransactionPageController(TransactionService transactionService,
                                     CategoryService categoryService) {
        this.transactionService = transactionService;
        this.categoryService = categoryService;
    }

    @GetMapping
    public String list(
            @RequestParam(required = false) TransactionType type,
            @RequestParam(required = false) LocalDate startDate,
            @RequestParam(required = false) LocalDate endDate,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            Model model) {

        if (startDate != null && endDate != null && startDate.isAfter(endDate)) {
            model.addAttribute("errorMessage", "The start date must be on or before the end date.");
            startDate = null;
            endDate = null;
        }

        PageRequest pageRequest = PageRequest.of(
                Math.max(page, 0),
                PAGE_SIZE,
                Sort.by(Sort.Order.desc("transactionDate"), Sort.Order.desc("id")));

        Page<TransactionResponse> transactions = transactionService.getMyTransactions(
                type, startDate, endDate, categoryId, q, pageRequest);

        boolean filtered = type != null || startDate != null || endDate != null
                || categoryId != null || (q != null && !q.isBlank());

        model.addAttribute("activePage", "transactions");
        model.addAttribute("transactions", transactions);
        model.addAttribute("totals", transactionService.getMyTotals(type, startDate, endDate, categoryId, q));
        model.addAttribute("categories", categoryService.getMyCategories());
        model.addAttribute("filtered", filtered);
        model.addAttribute("type", type);
        model.addAttribute("startDate", startDate);
        model.addAttribute("endDate", endDate);
        model.addAttribute("categoryId", categoryId);
        model.addAttribute("q", q);
        return "transactions/list";
    }

    @GetMapping("/new")
    public String newForm(@RequestParam(required = false) TransactionType type, Model model) {
        TransactionRequest form = new TransactionRequest();
        form.setType(type != null ? type : TransactionType.EXPENSE);
        form.setTransactionDate(LocalDate.now());
        return showForm(model, form, null);
    }

    @PostMapping
    public String create(@Valid @ModelAttribute("transactionForm") TransactionRequest form,
                         BindingResult result,
                         Model model,
                         RedirectAttributes redirect) {
        if (result.hasErrors()) {
            return showForm(model, form, null);
        }
        try {
            transactionService.createTransaction(form);
        } catch (CategoryNotFoundException ex) {
            result.rejectValue("categoryId", "category.notFound", "Please choose one of your categories");
            return showForm(model, form, null);
        }
        redirect.addFlashAttribute("successMessage", "Transaction added.");
        return "redirect:/transactions";
    }

    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable Long id, Model model, RedirectAttributes redirect) {
        try {
            TransactionResponse tx = transactionService.getTransaction(id);

            TransactionRequest form = new TransactionRequest();
            form.setTitle(tx.getTitle());
            form.setAmount(tx.getAmount());
            form.setDescription(tx.getDescription());
            form.setType(TransactionType.valueOf(tx.getType()));
            form.setTransactionDate(tx.getTransactionDate());
            form.setCategoryId(tx.getCategoryId());

            return showForm(model, form, id);
        } catch (TransactionNotFoundException ex) {
            redirect.addFlashAttribute("errorMessage", "That transaction no longer exists.");
            return "redirect:/transactions";
        }
    }

    @PostMapping("/{id}")
    public String update(@PathVariable Long id,
                         @Valid @ModelAttribute("transactionForm") TransactionRequest form,
                         BindingResult result,
                         Model model,
                         RedirectAttributes redirect) {
        if (result.hasErrors()) {
            return showForm(model, form, id);
        }
        try {
            transactionService.updateTransaction(id, form);
        } catch (CategoryNotFoundException ex) {
            result.rejectValue("categoryId", "category.notFound", "Please choose one of your categories");
            return showForm(model, form, id);
        } catch (TransactionNotFoundException ex) {
            redirect.addFlashAttribute("errorMessage", "That transaction no longer exists.");
            return "redirect:/transactions";
        }
        redirect.addFlashAttribute("successMessage", "Transaction updated.");
        return "redirect:/transactions";
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes redirect) {
        try {
            transactionService.deleteTransaction(id);
            redirect.addFlashAttribute("successMessage", "Transaction deleted.");
        } catch (TransactionNotFoundException ex) {
            redirect.addFlashAttribute("errorMessage", "That transaction no longer exists.");
        }
        return "redirect:/transactions";
    }

    private String showForm(Model model, TransactionRequest form, Long editingId) {
        model.addAttribute("activePage", "transactions");
        model.addAttribute("transactionForm", form);
        model.addAttribute("editingId", editingId);
        model.addAttribute("categories", categoryService.getMyCategories());
        model.addAttribute("types", TransactionType.values());
        return "transactions/form";
    }
}
