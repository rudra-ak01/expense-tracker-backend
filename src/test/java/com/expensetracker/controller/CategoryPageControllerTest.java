package com.expensetracker.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.BindingResult;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

import com.expensetracker.dto.request.CategoryRequest;
import com.expensetracker.dto.response.CategoryResponse;
import com.expensetracker.exception.CategoryInUseException;
import com.expensetracker.exception.CategoryNotFoundException;
import com.expensetracker.exception.DuplicateCategoryException;
import com.expensetracker.service.CategoryService;

@ExtendWith(MockitoExtension.class)
class CategoryPageControllerTest {

    @Mock
    private CategoryService categoryService;

    @InjectMocks
    private CategoryPageController controller;

    private final ExtendedModelMap model = new ExtendedModelMap();
    private final RedirectAttributesModelMap redirect = new RedirectAttributesModelMap();

    private static CategoryRequest form(String name) {
        return CategoryRequest.builder().name(name).build();
    }

    private static BindingResult bindingFor(CategoryRequest form) {
        return new BeanPropertyBindingResult(form, "categoryForm");
    }

    @Test
    void listShowsCategoriesWithEmptyAddForm() {
        when(categoryService.getMyCategories()).thenReturn(List.of(
                CategoryResponse.builder().id(1L).name("Food").build()));

        String view = controller.list(null, model, redirect);

        assertThat(view).isEqualTo("categories");
        assertThat(model.get("editingId")).isNull();
        assertThat(((CategoryRequest) model.get("categoryForm")).getName()).isNull();
        assertThat((List<?>) model.get("categories")).hasSize(1);
    }

    @Test
    void listWithEditParamPrefillsTheForm() {
        when(categoryService.getCategory(5L)).thenReturn(
                CategoryResponse.builder().id(5L).name("Food").description("Meals").build());

        String view = controller.list(5L, model, redirect);

        assertThat(view).isEqualTo("categories");
        assertThat(model.get("editingId")).isEqualTo(5L);
        CategoryRequest prefilled = (CategoryRequest) model.get("categoryForm");
        assertThat(prefilled.getName()).isEqualTo("Food");
        assertThat(prefilled.getDescription()).isEqualTo("Meals");
    }

    @Test
    void editingMissingCategoryRedirectsWithError() {
        when(categoryService.getCategory(5L)).thenThrow(new CategoryNotFoundException("Category not found"));

        String view = controller.list(5L, model, redirect);

        assertThat(view).isEqualTo("redirect:/categories");
        assertThat(redirect.getFlashAttributes().get("errorMessage")).asString().contains("no longer exists");
    }

    @Test
    void createTrimsNameSavesAndRedirectsWithSuccess() {
        CategoryRequest form = form("  Food  ");

        String view = controller.create(form, bindingFor(form), model, redirect);

        assertThat(view).isEqualTo("redirect:/categories");
        assertThat(form.getName()).isEqualTo("Food");
        verify(categoryService).createCategory(form);
        assertThat(redirect.getFlashAttributes().get("successMessage")).asString().contains("Food");
    }

    @Test
    void createWithValidationErrorsRedisplaysFormWithoutSaving() {
        CategoryRequest form = form("");
        BindingResult result = bindingFor(form);
        result.rejectValue("name", "NotBlank", "Category name is Required");

        String view = controller.create(form, result, model, redirect);

        assertThat(view).isEqualTo("categories");
        verify(categoryService, never()).createCategory(any());
    }

    @Test
    void createDuplicateShowsErrorOnNameField() {
        CategoryRequest form = form("Food");
        BindingResult result = bindingFor(form);
        when(categoryService.createCategory(form)).thenThrow(new DuplicateCategoryException("exists"));

        String view = controller.create(form, result, model, redirect);

        assertThat(view).isEqualTo("categories");
        assertThat(result.getFieldError("name")).isNotNull();
        assertThat(result.getFieldError("name").getDefaultMessage())
                .isEqualTo("You already have a category with this name");
    }

    @Test
    void updateSavesAndRedirects() {
        CategoryRequest form = form("Groceries");

        String view = controller.update(5L, form, bindingFor(form), model, redirect);

        assertThat(view).isEqualTo("redirect:/categories");
        verify(categoryService).updateCategory(5L, form);
    }

    @Test
    void updateDuplicateKeepsEditMode() {
        CategoryRequest form = form("Rent");
        BindingResult result = bindingFor(form);
        when(categoryService.updateCategory(5L, form)).thenThrow(new DuplicateCategoryException("exists"));

        String view = controller.update(5L, form, result, model, redirect);

        assertThat(view).isEqualTo("categories");
        assertThat(model.get("editingId")).isEqualTo(5L);
        assertThat(result.hasFieldErrors("name")).isTrue();
    }

    @Test
    void deleteUnusedCategoryShowsSuccess() {
        String view = controller.delete(5L, redirect);

        assertThat(view).isEqualTo("redirect:/categories");
        verify(categoryService).deleteCategory(5L);
        assertThat(redirect.getFlashAttributes()).containsKey("successMessage");
    }

    @Test
    void deleteCategoryInUseShowsFriendlyError() {
        doThrow(new CategoryInUseException("in use")).when(categoryService).deleteCategory(5L);

        String view = controller.delete(5L, redirect);

        assertThat(view).isEqualTo("redirect:/categories");
        assertThat(redirect.getFlashAttributes().get("errorMessage")).asString()
                .contains("still has transactions");
    }
}
