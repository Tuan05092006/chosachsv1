package com.example.chosachsv.repository;

import com.example.chosachsv.entity.Transaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface TransactionRepository extends JpaRepository<Transaction, Long> {

    List<Transaction> findAllByOrderByCreatedAtDesc();

    List<Transaction> findByUserIdOrderByCreatedAtDesc(Long userId);

    long countByType(String type);

    long countByStatus(String status);

    @Query("SELECT COALESCE(SUM(t.amount), 0.0) FROM Transaction t WHERE t.status = 'SUCCESS'")
    Double sumTotalRevenue();

    @Query("SELECT COALESCE(SUM(t.amount), 0.0) FROM Transaction t WHERE t.status = 'SUCCESS' AND t.type = :type")
    Double sumRevenueByType(@Param("type") String type);
}
