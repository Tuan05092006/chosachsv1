package com.example.chosachsv.controller;

import com.example.chosachsv.entity.Book;
import com.example.chosachsv.entity.Transaction;
import com.example.chosachsv.entity.User;
import com.example.chosachsv.repository.BookRepository;
import com.example.chosachsv.repository.TransactionRepository;
import com.example.chosachsv.repository.UserRepository;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDateTime;

@Controller
@RequestMapping("/payment")
public class PaymentController {

    @Autowired
    private BookRepository bookRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private UserRepository userRepository;

    // 1. Xử lý Đẩy tin lên Top (Phí: 2.000 VNĐ)
    @PostMapping("/bump-top")
    public String bumpTop(@RequestParam("bookId") Long bookId,
                          @RequestParam(value = "redirect", required = false) String redirectUrl,
                          HttpSession session,
                          org.springframework.web.servlet.mvc.support.RedirectAttributes redirectAttrs) {
        Book book = bookRepository.findById(bookId).orElse(null);
        if (book == null) {
            return "redirect:/?error=book_not_found";
        }

        User user = (User) session.getAttribute("loggedInUser");
        if (user == null) {
            user = book.getUser(); // Fallback nếu chưa đăng nhập
        }

        boolean isAdminDirect = "admin".equals(redirectUrl);

        if (isAdminDirect) {
            book.setBumpedAt(LocalDateTime.now());
            bookRepository.save(book);
        }

        // Ghi nhận giao dịch vào hệ thống (PENDING nếu sinh viên chuyển khoản, SUCCESS nếu Admin tạo trực tiếp)
        String txnCode = "TOP" + bookId + "-" + (System.currentTimeMillis() % 100000);
        Transaction txn = new Transaction(
                user,
                book,
                2000.0,
                "BUMP_TOP",
                "TPBank (5694 5888 888)",
                isAdminDirect ? "SUCCESS" : "PENDING",
                txnCode,
                isAdminDirect ? "Admin duyệt đẩy top trực tiếp" : "Yêu cầu Đẩy Top - Chờ kiểm tra STK TPBank 5694 5888 888 (MAI VAN TUAN)"
        );
        transactionRepository.save(txn);

        if (isAdminDirect) {
            return "redirect:/admin?tab=revenue&success=bump_success";
        }
        return "redirect:/sach/" + bookId + "?success=payment_submitted";
    }

    // 2. Xử lý Nâng cấp Sách VIP Nổi Bật (Phí: 10.000 VNĐ / 7 ngày hoặc 30.000 VNĐ / 30 ngày)
    @PostMapping("/upgrade-vip")
    public String upgradeVip(@RequestParam("bookId") Long bookId,
                             @RequestParam(value = "days", defaultValue = "7") int days,
                             @RequestParam(value = "redirect", required = false) String redirectUrl,
                             HttpSession session) {
        Book book = bookRepository.findById(bookId).orElse(null);
        if (book == null) {
            return "redirect:/?error=book_not_found";
        }

        User user = (User) session.getAttribute("loggedInUser");
        if (user == null) {
            user = book.getUser();
        }

        double fee = (days >= 30) ? 30000.0 : 10000.0;
        String type = (days >= 30) ? "VIP_30DAYS" : "VIP_7DAYS";
        boolean isAdminDirect = "admin".equals(redirectUrl);

        if (isAdminDirect) {
            book.setIsFeatured(true);
            book.setFeaturedUntil(LocalDateTime.now().plusDays(days));
            book.setBumpedAt(LocalDateTime.now());
            bookRepository.save(book);
        }

        // Ghi nhận doanh thu
        String txnCode = "VIP" + bookId + "-" + (System.currentTimeMillis() % 100000);
        Transaction txn = new Transaction(
                user,
                book,
                fee,
                type,
                "TPBank (5694 5888 888)",
                isAdminDirect ? "SUCCESS" : "PENDING",
                txnCode,
                isAdminDirect ? "Admin kích hoạt VIP " + days + " ngày trực tiếp" : "Yêu cầu Sách VIP " + days + " ngày - Chờ kiểm tra STK TPBank 5694 5888 888 (MAI VAN TUAN)"
        );
        transactionRepository.save(txn);

        if (isAdminDirect) {
            return "redirect:/admin?tab=revenue&success=vip_success";
        }
        return "redirect:/sach/" + bookId + "?success=vip_submitted";
    }
}
