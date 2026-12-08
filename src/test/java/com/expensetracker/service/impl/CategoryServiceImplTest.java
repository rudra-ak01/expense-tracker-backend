package com.expensetracker.service.impl;

import static com.expensetracker.support.TestData.category;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.expensetracker.dto.request.CategoryRequest;
import com.expensetracker.dto.response.CategoryResponse;
import com.expensetracker.entity.Category;
import com.expensetracker.entity.User;
import com.expensetracker.exception.CategoryInUseException;
import com.expensetracker.exception.CategoryNotFoundException;
import com.expensetracker.exception.DuplicateCategoryException;
import com.expensetracker.repository.CategoryRepository;
import com.expensetracker.repository.TransactionRepository;
import com.expensetracker.repository.UserRepository;
import com.expensetracker.support.TestData;

@ExtendWith(MockitoExtension.class)
class CategoryServiceImplTest {

    @Mock
    private CategoryRepository categoryRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private TransactionRepository transactionRepository;

    @InjectMocks
    private CategoryServiceImpl categoryService;

    private User user;

    @BeforeEach
    void setUp() {
        TestData.logIn();
        user = TestData.user();
        // lenient: some tests fail before the service looks the user up
        lenient().when(userRepository.findByEmail(TestData.EMAIL)).thenReturn(Optional.of(user));
    }

    @AfterEach
    void tearDown() {
        TestData.logOut();
    }

    private CategoryRequest request(String name) {
        return CategoryRequest.builder().name(name).description("desc").build();
    }

    @Test
    void createSavesNewCategoryForCurrentUser() {
        when(categoryRepository.existsByNameAndUser("Food", user)).thenReturn(false);
        when(categoryRepository.save(any(Category.class))).thenAnswer(inv -> {
            Category c = inv.getArgument(0);
            c.setId(5L);
            return c;
        });

        CategoryResponse response = categoryService.createCategory(request("Food"));

        assertThat(response.getId()).isEqualTo(5L);
        assertThat(response.getName()).isEqualTo("Food");
        assertThat(response.getTransactionCount()).isZero();
    }

    @Test
    void createRejectsDuplicateName() {
        when(categoryRepository.existsByNameAndUser("Food", user)).thenReturn(true);

        assertThatThrownBy(() -> categoryService.createCategory(request("Food")))
                .isInstanceOf(DuplicateCategoryException.class);
        verify(categoryRepository, never()).save(any());
    }

    @Test
    void listIncludesHowManyTransactionsUseEachCategory() {
        Category food = category(5, "Food", user);
        Category rent = category(6, "Rent", user);
        when(categoryRepository.findByUser(user)).thenReturn(List.of(food, rent));
        // One grouped query; categories with no transactions are absent from it
        List<Object[]> counts = new java.util.ArrayList<>();
        counts.add(new Object[]{5L, 12L});
        when(transactionRepository.countByCategories(List.of(food, rent))).thenReturn(counts);

        List<CategoryResponse> categories = categoryService.getMyCategories();

        assertThat(categories).extracting(CategoryResponse::getName).containsExactly("Food", "Rent");
        assertThat(categories).extracting(CategoryResponse::getTransactionCount).containsExactly(12L, 0L);
        verify(transactionRepository, never()).countByCategory(any());
    }

    @Test
    void emptyCategoryListSkipsTheCountQuery() {
        when(categoryRepository.findByUser(user)).thenReturn(List.of());

        assertThat(categoryService.getMyCategories()).isEmpty();
        verify(transactionRepository, never()).countByCategories(any());
    }

    @Test
    void getCategoryOfAnotherUserIsNotFound() {
        when(categoryRepository.findByIdAndUser(9L, user)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> categoryService.getCategory(9L))
                .isInstanceOf(CategoryNotFoundException.class);
    }

    @Test
    void updateRenamesCategory() {
        Category food = category(5, "Food", user);
        when(categoryRepository.findByIdAndUser(5L, user)).thenReturn(Optional.of(food));
        when(categoryRepository.existsByNameAndUserAndIdNot("Groceries", user, 5L)).thenReturn(false);

        CategoryResponse response = categoryService.updateCategory(5L, request("Groceries"));

        assertThat(food.getName()).isEqualTo("Groceries");
        assertThat(response.getName()).isEqualTo("Groceries");
    }

    @Test
    void updateRejectsNameUsedByAnotherCategory() {
        Category food = category(5, "Food", user);
        when(categoryRepository.findByIdAndUser(5L, user)).thenReturn(Optional.of(food));
        when(categoryRepository.existsByNameAndUserAndIdNot("Rent", user, 5L)).thenReturn(true);

        assertThatThrownBy(() -> categoryService.updateCategory(5L, request("Rent")))
                .isInstanceOf(DuplicateCategoryException.class);
        assertThat(food.getName()).isEqualTo("Food");
    }

    @Test
    void deleteRemovesUnusedCategory() {
        Category food = category(5, "Food", user);
        when(categoryRepository.findByIdAndUser(5L, user)).thenReturn(Optional.of(food));
        when(transactionRepository.existsByCategory(food)).thenReturn(false);

        categoryService.deleteCategory(5L);

        verify(categoryRepository).delete(food);
    }

    @Test
    void deleteRefusesCategoryThatStillHasTransactions() {
        Category food = category(5, "Food", user);
        when(categoryRepository.findByIdAndUser(5L, user)).thenReturn(Optional.of(food));
        when(transactionRepository.existsByCategory(food)).thenReturn(true);

        assertThatThrownBy(() -> categoryService.deleteCategory(5L))
                .isInstanceOf(CategoryInUseException.class);
        verify(categoryRepository, never()).delete(any());
    }
}
