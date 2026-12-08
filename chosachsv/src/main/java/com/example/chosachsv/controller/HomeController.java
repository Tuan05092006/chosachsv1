package com.example.chosachsv.controller;

import com.example.chosachsv.entity.Book;
import com.example.chosachsv.entity.Category;
import com.example.chosachsv.entity.ContactMessage;
import com.example.chosachsv.repository.BookRepository;
import com.example.chosachsv.repository.CategoryRepository;
import com.example.chosachsv.repository.ContactMessageRepository;
import com.example.chosachsv.service.EmailService;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

@Controller
public class HomeController {

    @Autowired
    private BookRepository bookRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ContactMessageRepository contactMessageRepository;

    @Autowired
    private EmailService emailService;

    @GetMapping({"/", "/index", "/home", "/danh-muc", "/lien-he"})
    public String home(HttpSession session, Model model, 
                       @RequestParam(value = "categoryId", required = false) Long categoryId,
                       @RequestParam(value = "keyword", required = false) String keyword) {
        
        List<Book> books = bookRepository.findAll();
        List<Category> categories = categoryRepository.findAll();
        if (books == null) {
            books = java.util.Collections.emptyList();
        }
        if (categories == null) {
            categories = java.util.Collections.emptyList();
        }

        // Chỉ hiển thị sách đã được duyệt (available hoặc null), ẩn sách đang chờ duyệt hoa hồng (pending_approval)
        books = books.stream()
                .filter(b -> "available".equalsIgnoreCase(b.getStatus()) || b.getStatus() == null)
                .toList();

        // Lọc theo danh mục nếu có chọn
        if (categoryId != null) {
            books = books.stream()
                    .filter(b -> b.getCategory() != null && b.getCategory().getId().equals(categoryId))
                    .toList();
        }

        // Tìm kiếm theo từ khóa nếu có nhập
        if (keyword != null && !keyword.trim().isEmpty()) {
            String kw = keyword.trim().toLowerCase();
            books = books.stream()
                    .filter(b -> (b.getTitle() != null && b.getTitle().toLowerCase().contains(kw))
                            || (b.getAuthor() != null && b.getAuthor().toLowerCase().contains(kw)))
                    .toList();
        }

        // Sắp xếp thông minh: Sách VIP lên đầu -> Sách vừa Đẩy Top -> Sách mới nhất
        books = books.stream()
                .sorted((b1, b2) -> {
                    boolean vip1 = Boolean.TRUE.equals(b1.getIsFeatured());
                    boolean vip2 = Boolean.TRUE.equals(b2.getIsFeatured());
                    if (vip1 != vip2) {
                        return vip2 ? 1 : -1;
                    }
                    if (b1.getBumpedAt() != null || b2.getBumpedAt() != null) {
                        if (b1.getBumpedAt() == null) return 1;
                        if (b2.getBumpedAt() == null) return -1;
                        int cmp = b2.getBumpedAt().compareTo(b1.getBumpedAt());
                        if (cmp != 0) return cmp;
                    }
                    return Long.compare(b2.getId() != null ? b2.getId() : 0L, b1.getId() != null ? b1.getId() : 0L);
                })
                .toList();

        model.addAttribute("books", books);
        model.addAttribute("categories", categories);
        model.addAttribute("selectedCategoryId", categoryId);
        model.addAttribute("keyword", keyword);

        return "index"; 
    }

    @GetMapping("/san-pham")
    public String products(HttpSession session, Model model,
                          @RequestParam(value = "categoryId", required = false) Long categoryId,
                          @RequestParam(value = "keyword", required = false) String keyword) {
        List<Book> books = bookRepository.findAll();
        List<Category> categories = categoryRepository.findAll();
        if (books == null) { books = java.util.Collections.emptyList(); }
        if (categories == null) { categories = java.util.Collections.emptyList(); }

        // Chỉ hiển thị sách đã được duyệt (available hoặc null)
        books = books.stream()
                .filter(b -> "available".equalsIgnoreCase(b.getStatus()) || b.getStatus() == null)
                .toList();

        if (categoryId != null) {
            books = books.stream()
                    .filter(b -> b.getCategory() != null && b.getCategory().getId().equals(categoryId))
                    .toList();
        }

        if (keyword != null && !keyword.trim().isEmpty()) {
            String kw = keyword.trim().toLowerCase();
            books = books.stream()
                    .filter(b -> (b.getTitle() != null && b.getTitle().toLowerCase().contains(kw))
                            || (b.getAuthor() != null && b.getAuthor().toLowerCase().contains(kw)))
                    .toList();
        }

        books = books.stream()
                .sorted((b1, b2) -> {
                    boolean vip1 = Boolean.TRUE.equals(b1.getIsFeatured());
                    boolean vip2 = Boolean.TRUE.equals(b2.getIsFeatured());
                    if (vip1 != vip2) {
                        return vip2 ? 1 : -1;
                    }
                    if (b1.getBumpedAt() != null || b2.getBumpedAt() != null) {
                        if (b1.getBumpedAt() == null) return 1;
                        if (b2.getBumpedAt() == null) return -1;
                        int cmp = b2.getBumpedAt().compareTo(b1.getBumpedAt());
                        if (cmp != 0) return cmp;
                    }
                    return Long.compare(b2.getId() != null ? b2.getId() : 0L,
                                        b1.getId() != null ? b1.getId() : 0L);
                })
                .toList();

        model.addAttribute("books", books);
        model.addAttribute("categories", categories);
        model.addAttribute("selectedCategoryId", categoryId);
        model.addAttribute("keyword", keyword);

        return "products";
    }

    // Xử lý lưu tin nhắn liên hệ từ sinh viên & gửi thông báo về Gmail điện thoại
    @PostMapping("/lien-he")
    public String submitContact(@RequestParam("name") String name,
                                @RequestParam("contactInfo") String contactInfo,
                                @RequestParam(value = "subject", required = false) String subject,
                                @RequestParam("content") String content) {
        if (name != null && !name.trim().isEmpty() && content != null && !content.trim().isEmpty()) {
            String trimmedName = name.trim();
            String trimmedContact = contactInfo != null ? contactInfo.trim() : "";
            String trimmedContent = content.trim();

            ContactMessage msg = new ContactMessage(trimmedName, trimmedContact, subject, trimmedContent);
            contactMessageRepository.save(msg);

            // Gửi email thông báo về Gmail điện thoại của quản trị viên (maivantuan658@gmail.com)
            emailService.sendContactNotificationAsync(trimmedName, trimmedContact, subject, trimmedContent);
        }
        return "redirect:/?contactSuccess=true#contact-section";
    }
}

