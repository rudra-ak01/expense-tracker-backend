package com.expensetracker.controller;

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

import com.expensetracker.dto.request.CategoryRequest;
import com.expensetracker.dto.response.CategoryResponse;
import com.expensetracker.exception.CategoryInUseException;
import com.expensetracker.exception.CategoryNotFoundException;
import com.expensetracker.exception.DuplicateCategoryException;
import com.expensetracker.service.CategoryService;

import jakarta.validation.Valid;

// Browser page for managing categories: list on the left, add/edit form on the right.
@Controller
@RequestMapping("/categories")
public class CategoryPageController {

    private final CategoryService categoryService;

    public CategoryPageController(CategoryService categoryService) {
        this.categoryService = categoryService;
    }

    @GetMapping
    public String list(@RequestParam(required = false) Long edit,
                       Model model,
                       RedirectAttributes redirect) {
        CategoryRequest form = new CategoryRequest();

        if (edit != null) {
            try {
                CategoryResponse category = categoryService.getCategory(edit);
                form.setName(category.getName());
                form.setDescription(category.getDescription());
            } catch (CategoryNotFoundException ex) {
                redirect.addFlashAttribute("errorMessage", "That category no longer exists.");
                return "redirect:/categories";
            }
        }

        return showPage(model, form, edit);
    }

    @PostMapping
    public String create(@Valid @ModelAttribute("categoryForm") CategoryRequest form,
                         BindingResult result,
                         Model model,
                         RedirectAttributes redirect) {
        trimName(form);
        if (result.hasErrors()) {
            return showPage(model, form, null);
        }
        try {
            categoryService.createCategory(form);
        } catch (DuplicateCategoryException ex) {
            result.rejectValue("name", "category.duplicate", "You already have a category with this name");
            return showPage(model, form, null);
        }
        redirect.addFlashAttribute("successMessage", "Category \"" + form.getName() + "\" added.");
        return "redirect:/categories";
    }

    @PostMapping("/{id}")
    public String update(@PathVariable Long id,
                         @Valid @ModelAttribute("categoryForm") CategoryRequest form,
                         BindingResult result,
                         Model model,
                         RedirectAttributes redirect) {
        trimName(form);
        if (result.hasErrors()) {
            return showPage(model, form, id);
        }
        try {
            categoryService.updateCategory(id, form);
        } catch (DuplicateCategoryException ex) {
            result.rejectValue("name", "category.duplicate", "You already have a category with this name");
            return showPage(model, form, id);
        } catch (CategoryNotFoundException ex) {
            redirect.addFlashAttribute("errorMessage", "That category no longer exists.");
            return "redirect:/categories";
        }
        redirect.addFlashAttribute("successMessage", "Category updated.");
        return "redirect:/categories";
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, RedirectAttributes redirect) {
        try {
            categoryService.deleteCategory(id);
            redirect.addFlashAttribute("successMessage", "Category deleted.");
        } catch (CategoryInUseException ex) {
            redirect.addFlashAttribute("errorMessage",
                    "This category still has transactions. Move or delete them first, then delete the category.");
        } catch (CategoryNotFoundException ex) {
            redirect.addFlashAttribute("errorMessage", "That category no longer exists.");
        }
        return "redirect:/categories";
    }

    private String showPage(Model model, CategoryRequest form, Long editingId) {
        model.addAttribute("activePage", "categories");
        model.addAttribute("categories", categoryService.getMyCategories());
        model.addAttribute("categoryForm", form);
        model.addAttribute("editingId", editingId);
        return "categories";
    }

    private void trimName(CategoryRequest form) {
        if (form.getName() != null) {
            form.setName(form.getName().trim());
        }
    }
}
