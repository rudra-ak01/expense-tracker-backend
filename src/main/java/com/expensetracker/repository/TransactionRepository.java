package com.expensetracker.repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.expensetracker.entity.Category;
import com.expensetracker.entity.Transaction;
import com.expensetracker.entity.User;
import com.expensetracker.enums.TransactionType;

public interface TransactionRepository
        extends JpaRepository<Transaction, Long> {

    Optional<Transaction> findByIdAndUser(Long id, User user);

    boolean existsByCategory(Category category);

    long countByCategory(Category category);

    // Transaction counts for many categories in one query.
    // Each row: [Long categoryId, Long count]; categories with no transactions are absent.
    @Query("""
        SELECT t.category.id, COUNT(t)
        FROM Transaction t
        WHERE t.category IN :categories
        GROUP BY t.category.id
        """)
    List<Object[]> countByCategories(@Param("categories") Collection<Category> categories);

    // All filters are optional (pass null to skip one).
    // keyword matches title, description or category name, case-insensitively.
    @Query(value = """
        SELECT t FROM Transaction t
        LEFT JOIN t.category c
        WHERE t.user = :user
        AND (:type IS NULL OR t.type = :type)
        AND (:startDate IS NULL OR t.transactionDate >= :startDate)
        AND (:endDate IS NULL OR t.transactionDate <= :endDate)
        AND (:categoryId IS NULL OR c.id = :categoryId)
        AND (:keyword IS NULL
             OR LOWER(t.title) LIKE LOWER(CONCAT('%', :keyword, '%'))
             OR LOWER(t.description) LIKE LOWER(CONCAT('%', :keyword, '%'))
             OR LOWER(c.name) LIKE LOWER(CONCAT('%', :keyword, '%')))
        """,
        countQuery = """
        SELECT COUNT(t) FROM Transaction t
        LEFT JOIN t.category c
        WHERE t.user = :user
        AND (:type IS NULL OR t.type = :type)
        AND (:startDate IS NULL OR t.transactionDate >= :startDate)
        AND (:endDate IS NULL OR t.transactionDate <= :endDate)
        AND (:categoryId IS NULL OR c.id = :categoryId)
        AND (:keyword IS NULL
             OR LOWER(t.title) LIKE LOWER(CONCAT('%', :keyword, '%'))
             OR LOWER(t.description) LIKE LOWER(CONCAT('%', :keyword, '%'))
             OR LOWER(c.name) LIKE LOWER(CONCAT('%', :keyword, '%')))
        """)
    @EntityGraph(attributePaths = "category")   // avoids one category query per row
    Page<Transaction> searchTransactions(
            @Param("user") User user,
            @Param("type") TransactionType type,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            @Param("categoryId") Long categoryId,
            @Param("keyword") String keyword,
            Pageable pageable);

    // Totals per year, month and type within a date range.
    // Each row: [Integer year, Integer month, TransactionType type, BigDecimal total]
    @Query("""
        SELECT YEAR(t.transactionDate), MONTH(t.transactionDate), t.type, SUM(t.amount)
        FROM Transaction t
        WHERE t.user = :user
          AND t.transactionDate BETWEEN :startDate AND :endDate
        GROUP BY YEAR(t.transactionDate), MONTH(t.transactionDate), t.type
        """)
    List<Object[]> calculateMonthlyTotalsByType(
            @Param("user") User user,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate);

    // Income/expense totals for the same filters as searchTransactions.
    // Each row: [TransactionType type, BigDecimal total]
    @Query("""
        SELECT t.type, SUM(t.amount)
        FROM Transaction t
        LEFT JOIN t.category c
        WHERE t.user = :user
        AND (:type IS NULL OR t.type = :type)
        AND (:startDate IS NULL OR t.transactionDate >= :startDate)
        AND (:endDate IS NULL OR t.transactionDate <= :endDate)
        AND (:categoryId IS NULL OR c.id = :categoryId)
        AND (:keyword IS NULL
             OR LOWER(t.title) LIKE LOWER(CONCAT('%', :keyword, '%'))
             OR LOWER(t.description) LIKE LOWER(CONCAT('%', :keyword, '%'))
             OR LOWER(c.name) LIKE LOWER(CONCAT('%', :keyword, '%')))
        GROUP BY t.type
        """)
    List<Object[]> sumByTypeForFilters(
            @Param("user") User user,
            @Param("type") TransactionType type,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            @Param("categoryId") Long categoryId,
            @Param("keyword") String keyword);

    // Totals per category (largest first) within a date range.
    // Transactions without a category come back with a null id and name.
    // Each row: [Long categoryId, String categoryName, BigDecimal total]
    @Query("""
        SELECT c.id, c.name, SUM(t.amount)
        FROM Transaction t
        LEFT JOIN t.category c
        WHERE t.user = :user
          AND t.type = :type
          AND t.transactionDate BETWEEN :startDate AND :endDate
        GROUP BY c.id, c.name
        ORDER BY SUM(t.amount) DESC
        """)
    List<Object[]> calculateCategoryTotalsBetween(
            @Param("user") User user,
            @Param("type") TransactionType type,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate);

    // Get recent transactions for the logged-in user, with their categories
    @EntityGraph(attributePaths = "category")
    Page<Transaction> findByUser(
            User user,
            Pageable pageable);

}