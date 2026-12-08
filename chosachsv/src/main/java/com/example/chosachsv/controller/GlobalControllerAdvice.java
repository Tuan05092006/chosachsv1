package com.example.chosachsv.controller;

import com.example.chosachsv.entity.Category;
import com.example.chosachsv.repository.CategoryRepository;
import com.example.chosachsv.service.CartService;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import java.util.Collections;
import java.util.List;

/**
 * Cung cấp số lượng giỏ hàng và danh mục dùng chung cho navbar trên toàn bộ trang.
 */
@ControllerAdvice
public class GlobalControllerAdvice {

    @Autowired
    private CartService cartService;

    @Autowired
    private CategoryRepository categoryRepository;

    @ModelAttribute("cartCount")
    public int populateCartCount(HttpSession session) {
        try {
            return cartService.getCartCount(session);
        } catch (Exception e) {
            return 0;
        }
    }

    @ModelAttribute("categories")
    public List<Category> populateCategories() {
        try {
            return categoryRepository.findAll();
        } catch (Exception e) {
            return Collections.emptyList();
        }
    }
}
