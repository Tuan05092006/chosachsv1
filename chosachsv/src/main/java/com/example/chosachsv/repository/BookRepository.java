package com.example.chosachsv.repository;

import com.example.chosachsv.entity.Book;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface BookRepository extends JpaRepository<Book, Long> {
    long countByStatus(String status);
    List<Book> findAllByOrderByIdDesc();
    List<Book> findByCategoryIdOrderByIdDesc(Long categoryId);
}
