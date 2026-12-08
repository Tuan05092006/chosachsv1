package com.example.chosachsv.controller;

import com.example.chosachsv.entity.Book;
import com.example.chosachsv.entity.Category;
import com.example.chosachsv.entity.Transaction;
import com.example.chosachsv.entity.User;
import com.example.chosachsv.repository.BookRepository;
import com.example.chosachsv.repository.CategoryRepository;
import com.example.chosachsv.repository.TransactionRepository;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;

import java.util.List;

@Controller
public class BookController {

    @Autowired
    private BookRepository bookRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private com.example.chosachsv.repository.UserRepository userRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    // 1. Hiển thị form đăng sách
    @GetMapping("/dang-sach")
    public String showAddBookForm(HttpSession session, Model model) {
        // Kiểm tra bảo mật: Bắt buộc phải đăng nhập mới được đăng sách
        User loggedInUser = (User) session.getAttribute("loggedInUser");
        if (loggedInUser == null) {
            return "redirect:/dang-nhap";
        }

        // Lấy danh sách các Khoa/Ngành từ DB để sinh viên chọn
        List<Category> categories = categoryRepository.findAll();
        
        Book newBook = new Book();
        if (loggedInUser.getPhone() != null && !loggedInUser.getPhone().trim().isEmpty()) {
            newBook.setPhone(loggedInUser.getPhone().trim());
        }
        if (loggedInUser.getEmail() != null && !loggedInUser.getEmail().trim().isEmpty()) {
            newBook.setEmail(loggedInUser.getEmail().trim());
        }

        model.addAttribute("categories", categories);
        model.addAttribute("book", newBook);
        
        return "add-book"; 
    }

    // 2. Xử lý lưu sách vào Database & Tạo giao dịch thu phí hoa hồng 8%
    @PostMapping("/dang-sach")
    public String processAddBook(Book book, HttpSession session) {
        User loggedInUser = (User) session.getAttribute("loggedInUser");
        if (loggedInUser == null) {
            return "redirect:/dang-nhap";
        }

        // Gắn thông tin: Cuốn sách này là do User đang đăng nhập đăng lên
        book.setUser(loggedInUser);

        // Đồng bộ cập nhật SĐT vào User nếu user chưa có SĐT
        if (book.getPhone() != null && !book.getPhone().trim().isEmpty()) {
            if (loggedInUser.getPhone() == null || loggedInUser.getPhone().trim().isEmpty()) {
                loggedInUser.setPhone(book.getPhone().trim());
                userRepository.save(loggedInUser);
                session.setAttribute("loggedInUser", loggedInUser);
            }
        }

        // Xử lý Gmail liên hệ của người bán (nếu để trống thì lấy mặc định theo email tài khoản đăng nhập)
        if (book.getEmail() != null && !book.getEmail().trim().isEmpty()) {
            book.setEmail(book.getEmail().trim());
        } else if (loggedInUser.getEmail() != null && !loggedInUser.getEmail().trim().isEmpty()) {
            book.setEmail(loggedInUser.getEmail().trim());
        }

        // ====== TÍNH HOA HỒNG 8% CHO ADMIN ======
        double price = book.getPrice() != null ? book.getPrice() : 0.0;
        if (price > 0) {
            double commissionRate = 0.08; // 8% hoa hồng nền tảng
            double fee = Math.round(price * commissionRate);
            double sellerReceives = price - fee;
            book.setCommissionFee(fee);
            book.setSellerReceives(sellerReceives);
            book.setStatus("pending_approval"); // Chờ quét QR chuyển khoản hoa hồng và Admin duyệt!

            // Lưu sách vào Database
            Book savedBook = bookRepository.save(book);

            // Tạo giao dịch PENDING chờ chuyển khoản về STK Admin TPBank
            String txnCode = "HH" + savedBook.getId() + "-" + (System.currentTimeMillis() % 100000);
            Transaction txn = new Transaction(
                    loggedInUser,
                    savedBook,
                    fee,
                    "COMMISSION_8%",
                    "TPBank (5694 5888 888)",
                    "PENDING",
                    txnCode,
                    "Hoa hồng sàn 8% tin đăng: " + savedBook.getTitle()
            );
            transactionRepository.save(txn);

            // Chuyển hướng ngay sang màn hình quét QR thanh toán hoa hồng
            return "redirect:/dang-sach/thanh-toan-hoa-hong/" + savedBook.getId();
        } else {
            // Sách tặng miễn phí (0 đ): không thu hoa hồng -> duyệt hiển thị ngay
            book.setCommissionFee(0.0);
            book.setSellerReceives(0.0);
            book.setStatus("available");
            Book savedBook = bookRepository.save(book);
            return "redirect:/sach/" + savedBook.getId() + "?success=free_posted";
        }
    }

    // 2.1 Màn hình quét QR chuyển khoản hoa hồng 8% về tài khoản TPBank của Admin
    @GetMapping("/dang-sach/thanh-toan-hoa-hong/{id}")
    public String showCommissionPaymentPage(@PathVariable("id") Long id, HttpSession session, Model model) {
        User loggedInUser = (User) session.getAttribute("loggedInUser");
        if (loggedInUser == null) {
            return "redirect:/dang-nhap";
        }

        Book book = bookRepository.findById(id).orElse(null);
        if (book == null) {
            return "redirect:/?error=not_found";
        }

        Transaction txn = transactionRepository.findAllByOrderByCreatedAtDesc().stream()
                .filter(t -> t.getBook() != null && t.getBook().getId().equals(id) && "COMMISSION_8%".equalsIgnoreCase(t.getType()))
                .findFirst()
                .orElse(null);

        model.addAttribute("book", book);
        model.addAttribute("txn", txn);
        return "commission-payment";
    }

    // 2.2 Xử lý xác nhận người bán đã chuyển khoản hoa hồng
    @PostMapping("/dang-sach/xac-nhan-chuyen-khoan/{id}")
    public String confirmCommissionTransfer(@PathVariable("id") Long id, HttpSession session) {
        User loggedInUser = (User) session.getAttribute("loggedInUser");
        if (loggedInUser == null) {
            return "redirect:/dang-nhap";
        }
        return "redirect:/dang-sach/thanh-toan-hoa-hong/" + id + "?submitted=true";
    }


    // 3. Hiển thị chi tiết sách
    @GetMapping("/sach/{id}")
    public String showBookDetail(@PathVariable("id") Long id, Model model) {
        Book book = bookRepository.findById(id).orElse(null);
        if (book == null) {
            return "redirect:/?error=not_found";
        }

        // Lấy danh sách sách liên quan cùng danh mục
        List<Book> relatedBooks = bookRepository.findAll().stream()
                .filter(b -> b.getCategory() != null 
                        && book.getCategory() != null 
                        && b.getCategory().getId().equals(book.getCategory().getId())
                        && !b.getId().equals(book.getId()))
                .limit(4)
                .toList();

        model.addAttribute("book", book);
        model.addAttribute("relatedBooks", relatedBooks);
        model.addAttribute("categories", categoryRepository.findAll());
        return "book-detail";
    }
}
