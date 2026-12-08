package com.example.chosachsv.repository;

import com.example.chosachsv.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {
    User findByEmail(String email);
    User findByStudentCode(String studentCode);
    boolean existsByEmail(String email);
    boolean existsByStudentCode(String studentCode);
    List<User> findAllByOrderByIdDesc();
}
