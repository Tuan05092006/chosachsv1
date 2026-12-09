package com.example.chosachsv.controller;

import com.example.chosachsv.entity.Book;
import com.example.chosachsv.entity.Category;
import com.example.chosachsv.entity.ContactMessage;
import com.example.chosachsv.entity.Order;
import com.example.chosachsv.entity.OrderItem;
import com.example.chosachsv.entity.Transaction;
import com.example.chosachsv.entity.User;
import com.example.chosachsv.repository.BookRepository;
import com.example.chosachsv.repository.CartItemRepository;
import com.example.chosachsv.repository.CategoryRepository;
import com.example.chosachsv.repository.ContactMessageRepository;
import com.example.chosachsv.repository.OrderItemRepository;
import com.example.chosachsv.repository.OrderRepository;
import com.example.chosachsv.repository.TransactionRepository;
import com.example.chosachsv.repository.UserRepository;
import com.example.chosachsv.service.OrderService;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.net.InetAddress;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Controller
@RequestMapping("/admin")
public class AdminController {

    @Autowired
    private BookRepository bookRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ContactMessageRepository contactMessageRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private OrderItemRepository orderItemRepository;

    @Autowired
    private CartItemRepository cartItemRepository;

    @Autowired
    private OrderService orderService;

    @Value("${app.payment.webhook-secret:chosachsv-webhook-2026}")
    private String webhookSecret;

    // Helper kiểm tra quyền Admin
    private boolean isAdmin(HttpSession session) {
        User user = (User) session.getAttribute("loggedInUser");
        return user != null && "admin".equalsIgnoreCase(user.getRole());
    }

    // 1. Trang quản trị chính (hỗ trợ các tab: dashboard, books, categories, users,
    // contacts)
    @GetMapping({ "", "/", "/dashboard" })
    public String adminDashboard(HttpSession session, Model model,
            @RequestParam(value = "tab", defaultValue = "dashboard") String tab,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "categoryId", required = false) Long categoryId,
            @RequestParam(value = "status", required = false) String status) {

        // Kiểm tra quyền truy cập
        User currentUser = (User) session.getAttribute("loggedInUser");
        if (currentUser == null) {
            return "redirect:/dang-nhap?adminRequired=true";
        }
        if (!"admin".equalsIgnoreCase(currentUser.getRole())) {
            model.addAttribute("error",
                    "Tài khoản của bạn chưa có quyền Quản trị viên (Admin). Vui lòng liên hệ BQT hoặc chuyển quyền để tiếp tục.");
            model.addAttribute("currentUser", currentUser);
            return "admin/access-denied";
        }

        // Lấy danh sách tổng hợp
        List<Book> allBooks = bookRepository.findAllByOrderByIdDesc();
        List<Category> allCategories = categoryRepository.findAll();
        List<User> allUsers = userRepository.findAllByOrderByIdDesc();
        List<ContactMessage> allContacts = contactMessageRepository.findAllByOrderByIdDesc();

        // Thống kê số liệu
        long totalBooks = allBooks.size();
        long availableBooks = allBooks.stream()
                .filter(b -> "available".equalsIgnoreCase(b.getStatus()) || b.getStatus() == null).count();
        long soldBooks = allBooks.stream().filter(b -> "sold".equalsIgnoreCase(b.getStatus())).count();
        long hiddenBooks = allBooks.stream().filter(b -> "hidden".equalsIgnoreCase(b.getStatus())).count();
        long totalUsers = allUsers.size();
        long totalCategories = allCategories.size();
        long totalContacts = allContacts.size();
        long unresolvedContacts = allContacts.stream().filter(c -> !c.isResolved()).count();

        // Đếm số lượng sách theo từng danh mục
        Map<Long, Long> bookCountByCategory = new HashMap<>();
        for (Category cat : allCategories) {
            long count = allBooks.stream()
                    .filter(b -> b.getCategory() != null && b.getCategory().getId().equals(cat.getId())).count();
            bookCountByCategory.put(cat.getId(), count);
        }

        // Lọc sách nếu đang ở tab 'books'
        List<Book> filteredBooks = allBooks;
        if (categoryId != null) {
            filteredBooks = filteredBooks.stream()
                    .filter(b -> b.getCategory() != null && b.getCategory().getId().equals(categoryId))
                    .toList();
        }
        if (status != null && !status.trim().isEmpty()) {
            filteredBooks = filteredBooks.stream()
                    .filter(b -> status.equalsIgnoreCase(b.getStatus()))
                    .toList();
        }
        if (keyword != null && !keyword.trim().isEmpty()) {
            String kw = keyword.trim().toLowerCase();
            filteredBooks = filteredBooks.stream()
                    .filter(b -> (b.getTitle() != null && b.getTitle().toLowerCase().contains(kw))
                            || (b.getAuthor() != null && b.getAuthor().toLowerCase().contains(kw))
                            || (b.getUser() != null && b.getUser().getName().toLowerCase().contains(kw)))
                    .toList();
        }

        // Thống kê Doanh thu & Dịch vụ hoa hồng
        List<Transaction> allTransactions = transactionRepository.findAllByOrderByCreatedAtDesc();
        Double totalRevenue = transactionRepository.sumTotalRevenue();
        if (totalRevenue == null)
            totalRevenue = 0.0;
        long totalBumpTxns = allTransactions.stream().filter(t -> "BUMP_TOP".equalsIgnoreCase(t.getType())).count();
        long totalVipTxns = allTransactions.stream().filter(t -> t.getType() != null && t.getType().startsWith("VIP"))
                .count();
        long totalCommissionTxns = allTransactions.stream().filter(
                t -> t.getType() != null && (t.getType().contains("COMMISSION") || t.getType().contains("HOA_HONG")))
                .count();
        Double totalCommissionRevenue = allTransactions.stream()
                .filter(t -> "SUCCESS".equalsIgnoreCase(t.getStatus()) && t.getType() != null
                        && (t.getType().contains("COMMISSION") || t.getType().contains("HOA_HONG")))
                .mapToDouble(Transaction::getAmount).sum();
        long totalVipActiveBooks = allBooks.stream().filter(b -> Boolean.TRUE.equals(b.getIsFeatured())).count();
        long pendingTxnsCount = allTransactions.stream().filter(t -> "PENDING".equalsIgnoreCase(t.getStatus())).count();
        long pendingBooksCount = allBooks.stream().filter(b -> "pending_approval".equalsIgnoreCase(b.getStatus()))
                .count();

        model.addAttribute("tab", tab);
        model.addAttribute("currentUser", currentUser);
        model.addAttribute("totalBooks", totalBooks);
        model.addAttribute("availableBooks", availableBooks);
        model.addAttribute("pendingBooksCount", pendingBooksCount);
        model.addAttribute("soldBooks", soldBooks);
        model.addAttribute("hiddenBooks", hiddenBooks);
        model.addAttribute("totalUsers", totalUsers);
        model.addAttribute("totalCategories", totalCategories);
        model.addAttribute("totalContacts", totalContacts);
        model.addAttribute("unresolvedContacts", unresolvedContacts);

        model.addAttribute("allTransactions", allTransactions);
        model.addAttribute("totalRevenue", totalRevenue);
        model.addAttribute("totalBumpTxns", totalBumpTxns);
        model.addAttribute("totalVipTxns", totalVipTxns);
        model.addAttribute("totalCommissionTxns", totalCommissionTxns);
        model.addAttribute("totalCommissionRevenue", totalCommissionRevenue);
        model.addAttribute("totalVipActiveBooks", totalVipActiveBooks);
        model.addAttribute("pendingTxnsCount", pendingTxnsCount);

        model.addAttribute("allBooks", filteredBooks);
        model.addAttribute("allCategories", allCategories);
        model.addAttribute("allUsers", allUsers);
        model.addAttribute("allContacts", allContacts);
        model.addAttribute("bookCountByCategory", bookCountByCategory);
        model.addAttribute("selectedCategoryId", categoryId);
        model.addAttribute("selectedStatus", status);
        model.addAttribute("keyword", keyword);

        // Danh sách 6 cuốn sách mới đăng gần nhất cho tab tổng quan
        model.addAttribute("recentBooks", allBooks.stream().limit(6).toList());
        // Danh sách 5 người dùng mới nhất cho tab tổng quan
        model.addAttribute("recentUsers", allUsers.stream().limit(5).toList());

        // Danh sách đơn hàng cho tab 'orders'
        List<Order> allOrders = orderRepository.findAllByOrderByCreatedAtDesc();
        long pendingOrdersCount = allOrders.stream().filter(o -> "PENDING".equalsIgnoreCase(o.getStatus())).count();
        model.addAttribute("allOrders", allOrders);
        model.addAttribute("totalOrders", allOrders.size());
        model.addAttribute("pendingOrdersCount", pendingOrdersCount);

        String lanIp = "localhost";
        try {
            lanIp = InetAddress.getLocalHost().getHostAddress();
        } catch (Exception ignored) {
        }
        model.addAttribute("webhookSecret", webhookSecret);
        model.addAttribute("serverLanIp", lanIp);

        return "admin/dashboard";
    }

    // 2. Cập nhật trạng thái sách (available / sold / hidden)
    @PostMapping("/books/status")
    public String updateBookStatus(HttpSession session,
            @RequestParam("bookId") Long bookId,
            @RequestParam("status") String newStatus) {
        if (!isAdmin(session))
            return "redirect:/dang-nhap";

        Book book = bookRepository.findById(bookId).orElse(null);
        if (book != null) {
            book.setStatus(newStatus);
            bookRepository.save(book);
        }
        return "redirect:/admin?tab=books&success=status_updated";
    }

    // 3. Xóa sách
    @PostMapping("/books/delete")
    @org.springframework.transaction.annotation.Transactional
    public String deleteBook(HttpSession session, @RequestParam("bookId") Long bookId) {
        if (!isAdmin(session))
            return "redirect:/dang-nhap";

        cartItemRepository.deleteByBookId(bookId);
        List<OrderItem> linkedOrderItems = orderItemRepository.findByBookId(bookId);
        for (OrderItem oi : linkedOrderItems) {
            oi.setBook(null);
            orderItemRepository.save(oi);
        }
        bookRepository.deleteById(bookId);
        return "redirect:/admin?tab=books&success=book_deleted";
    }

    // 3.1 Cập nhật trạng thái đơn hàng từ Admin
    @PostMapping("/orders/status")
    public String updateOrderStatus(HttpSession session,
                                    @RequestParam("orderId") Long orderId,
                                    @RequestParam("status") String status) {
        if (!isAdmin(session))
            return "redirect:/dang-nhap";

        orderService.updateOrderStatus(orderId, status);
        return "redirect:/admin?tab=orders&success=order_updated";
    }

    // 4. Thêm danh mục mới
    @PostMapping("/categories/add")
    public String addCategory(HttpSession session,
            @RequestParam("name") String name,
            @RequestParam(value = "description", required = false) String description) {
        if (!isAdmin(session))
            return "redirect:/dang-nhap";

        if (name != null && !name.trim().isEmpty()) {
            Category category = new Category();
            category.setName(name.trim());
            category.setDescription(description != null ? description.trim() : "");
            categoryRepository.save(category);
        }
        return "redirect:/admin?tab=categories&success=category_added";
    }

    // 5. Sửa danh mục
    @PostMapping("/categories/edit")
    public String editCategory(HttpSession session,
            @RequestParam("id") Long id,
            @RequestParam("name") String name,
            @RequestParam(value = "description", required = false) String description) {
        if (!isAdmin(session))
            return "redirect:/dang-nhap";

        Category category = categoryRepository.findById(id).orElse(null);
        if (category != null && name != null && !name.trim().isEmpty()) {
            category.setName(name.trim());
            category.setDescription(description != null ? description.trim() : "");
            categoryRepository.save(category);
        }
        return "redirect:/admin?tab=categories&success=category_updated";
    }

    // 6. Xóa danh mục
    @PostMapping("/categories/delete")
    public String deleteCategory(HttpSession session, @RequestParam("id") Long id) {
        if (!isAdmin(session))
            return "redirect:/dang-nhap";

        try {
            categoryRepository.deleteById(id);
            return "redirect:/admin?tab=categories&success=category_deleted";
        } catch (Exception e) {
            return "redirect:/admin?tab=categories&error=cannot_delete";
        }
    }

    // 7. Khóa / Mở khóa người dùng
    @PostMapping("/users/toggle-status")
    public String toggleUserStatus(HttpSession session, @RequestParam("userId") Long userId) {
        if (!isAdmin(session))
            return "redirect:/dang-nhap";

        User user = userRepository.findById(userId).orElse(null);
        if (user != null) {
            user.setActive(!user.isActive());
            userRepository.save(user);
        }
        return "redirect:/admin?tab=users&success=user_updated";
    }

    // 8. Chuyển quyền tài khoản (admin <-> student)
    @PostMapping("/users/toggle-role")
    public String toggleUserRole(HttpSession session, @RequestParam("userId") Long userId) {
        if (!isAdmin(session))
            return "redirect:/dang-nhap";

        User user = userRepository.findById(userId).orElse(null);
        if (user != null) {
            if ("admin".equalsIgnoreCase(user.getRole())) {
                user.setRole("student");
            } else {
                user.setRole("admin");
            }
            userRepository.save(user);
        }
        return "redirect:/admin?tab=users&success=role_updated";
    }

    // 9. Đánh dấu đã xử lý / chưa xử lý tin nhắn liên hệ
    @PostMapping("/contacts/toggle-status")
    public String toggleContactStatus(HttpSession session, @RequestParam("contactId") Long contactId) {
        if (!isAdmin(session))
            return "redirect:/dang-nhap";

        ContactMessage msg = contactMessageRepository.findById(contactId).orElse(null);
        if (msg != null) {
            msg.setResolved(!msg.isResolved());
            contactMessageRepository.save(msg);
        }
        return "redirect:/admin?tab=contacts&success=contact_status_updated";
    }

    // 10. Xóa tin nhắn liên hệ
    @PostMapping("/contacts/delete")
    public String deleteContact(HttpSession session, @RequestParam("contactId") Long contactId) {
        if (!isAdmin(session))
            return "redirect:/dang-nhap";

        contactMessageRepository.deleteById(contactId);
        return "redirect:/admin?tab=contacts&success=contact_deleted";
    }

    // 11. Bật/Tắt trạng thái VIP trực tiếp từ Admin
    @PostMapping("/books/toggle-vip")
    public String toggleBookVip(HttpSession session, @RequestParam("bookId") Long bookId) {
        if (!isAdmin(session))
            return "redirect:/dang-nhap";

        Book book = bookRepository.findById(bookId).orElse(null);
        if (book != null) {
            boolean current = Boolean.TRUE.equals(book.getIsFeatured());
            book.setIsFeatured(!current);
            if (!current) {
                book.setFeaturedUntil(java.time.LocalDateTime.now().plusDays(7));
                book.setBumpedAt(java.time.LocalDateTime.now());
            } else {
                book.setFeaturedUntil(null);
            }
            bookRepository.save(book);
        }
        return "redirect:/admin?tab=books&success=vip_toggled";
    }

    // 12. Xóa lịch sử giao dịch doanh thu
    @PostMapping("/transactions/delete")
    public String deleteTransaction(HttpSession session, @RequestParam("transactionId") Long transactionId) {
        if (!isAdmin(session))
            return "redirect:/dang-nhap";

        transactionRepository.deleteById(transactionId);
        return "redirect:/admin?tab=revenue&success=transaction_deleted";
    }

    // 13. Duyệt giao dịch thanh toán (Kích hoạt Đẩy Top, VIP hoặc Phí hoa hồng cho
    // sách)
    @PostMapping("/transactions/approve")
    public String approveTransaction(HttpSession session, @RequestParam("transactionId") Long transactionId) {
        if (!isAdmin(session))
            return "redirect:/dang-nhap";

        Transaction txn = transactionRepository.findById(transactionId).orElse(null);
        if (txn != null) {
            txn.setStatus("SUCCESS");
            txn.setCreatedAt(java.time.LocalDateTime.now());
            if (txn.getBook() != null) {
                Book book = txn.getBook();
                if ("BUMP_TOP".equalsIgnoreCase(txn.getType())) {
                    book.setBumpedAt(java.time.LocalDateTime.now());
                } else if (txn.getType() != null && txn.getType().startsWith("VIP")) {
                    book.setIsFeatured(true);
                    int days = txn.getType().contains("30") ? 30 : 7;
                    book.setFeaturedUntil(java.time.LocalDateTime.now().plusDays(days));
                    book.setBumpedAt(java.time.LocalDateTime.now());
                } else if (txn.getType() != null
                        && (txn.getType().contains("COMMISSION") || txn.getType().contains("HOA_HONG"))) {
                    book.setStatus("available"); // Duyệt nộp hoa hồng -> Sách được hiển thị công khai lên sàn!
                }
                bookRepository.save(book);
            }
            transactionRepository.save(txn);
        }
        return "redirect:/admin?tab=revenue&success=transaction_approved";
    }

    // 14. Từ chối giao dịch (chưa nhận được tiền)
    @PostMapping("/transactions/reject")
    public String rejectTransaction(HttpSession session, @RequestParam("transactionId") Long transactionId) {
        if (!isAdmin(session))
            return "redirect:/dang-nhap";

        Transaction txn = transactionRepository.findById(transactionId).orElse(null);
        if (txn != null) {
            txn.setStatus("FAILED");
            if (txn.getBook() != null && txn.getType() != null
                    && (txn.getType().contains("COMMISSION") || txn.getType().contains("HOA_HONG"))) {
                txn.getBook().setStatus("hidden"); // Tạm ẩn sách nếu từ chối hoa hồng
                bookRepository.save(txn.getBook());
            }
            transactionRepository.save(txn);
        }
        return "redirect:/admin?tab=revenue&success=transaction_rejected";
    }

    // 14.1 Duyệt nhanh sách và hoa hồng từ Tab Quản Lý Sách
    @PostMapping("/books/quick-approve")
    public String quickApproveBook(HttpSession session, @RequestParam("bookId") Long bookId) {
        if (!isAdmin(session))
            return "redirect:/dang-nhap";

        Book book = bookRepository.findById(bookId).orElse(null);
        if (book != null) {
            book.setStatus("available");
            bookRepository.save(book);

            List<Transaction> txns = transactionRepository.findAllByOrderByCreatedAtDesc();
            for (Transaction t : txns) {
                if (t.getBook() != null && t.getBook().getId().equals(bookId)
                        && t.getType() != null
                        && (t.getType().contains("COMMISSION") || t.getType().contains("HOA_HONG"))
                        && "PENDING".equalsIgnoreCase(t.getStatus())) {
                    t.setStatus("SUCCESS");
                    transactionRepository.save(t);
                    break;
                }
            }
        }
        return "redirect:/admin?tab=books&success=book_approved";
    }

    // 15. Thêm giao dịch hoa hồng mới thủ công
    @PostMapping("/transactions/create")
    public String createTransaction(HttpSession session,
            @RequestParam(value = "userId", required = false) Long userId,
            @RequestParam("bookId") Long bookId,
            @RequestParam("amount") Double amount,
            @RequestParam("type") String type,
            @RequestParam(value = "paymentMethod", defaultValue = "TPBank (5694 5888 888)") String paymentMethod,
            @RequestParam(value = "status", defaultValue = "SUCCESS") String status,
            @RequestParam(value = "note", required = false) String note) {
        if (!isAdmin(session))
            return "redirect:/dang-nhap";

        Book book = bookRepository.findById(bookId).orElse(null);
        User user = null;
        if (userId != null) {
            user = userRepository.findById(userId).orElse(null);
        } else if (book != null) {
            user = book.getUser();
        }

        String txnCode = (type != null && type.startsWith("VIP") ? "VIP" : "TOP") + bookId + "-"
                + (System.currentTimeMillis() % 100000);
        Transaction txn = new Transaction(user, book, amount, type, paymentMethod, status, txnCode, note);
        transactionRepository.save(txn);

        if ("SUCCESS".equalsIgnoreCase(status) && book != null) {
            if ("BUMP_TOP".equalsIgnoreCase(type)) {
                book.setBumpedAt(java.time.LocalDateTime.now());
            } else if (type != null && type.startsWith("VIP")) {
                book.setIsFeatured(true);
                int days = type.contains("30") ? 30 : 7;
                book.setFeaturedUntil(java.time.LocalDateTime.now().plusDays(days));
                book.setBumpedAt(java.time.LocalDateTime.now());
            }
            bookRepository.save(book);
        }
        return "redirect:/admin?tab=revenue&success=transaction_created";
    }

    // 16. Chỉnh sửa thông tin giao dịch (Sửa)
    @PostMapping("/transactions/update")
    public String updateTransaction(HttpSession session,
            @RequestParam("transactionId") Long transactionId,
            @RequestParam("amount") Double amount,
            @RequestParam("type") String type,
            @RequestParam("status") String status,
            @RequestParam(value = "note", required = false) String note) {
        if (!isAdmin(session))
            return "redirect:/dang-nhap";

        Transaction txn = transactionRepository.findById(transactionId).orElse(null);
        if (txn != null) {
            boolean becameSuccess = !"SUCCESS".equalsIgnoreCase(txn.getStatus()) && "SUCCESS".equalsIgnoreCase(status);
            txn.setAmount(amount);
            txn.setType(type);
            txn.setStatus(status);
            txn.setNote(note);
            transactionRepository.save(txn);

            if (becameSuccess && txn.getBook() != null) {
                Book book = txn.getBook();
                if ("BUMP_TOP".equalsIgnoreCase(type)) {
                    book.setBumpedAt(java.time.LocalDateTime.now());
                } else if (type != null && type.startsWith("VIP")) {
                    book.setIsFeatured(true);
                    int days = type.contains("30") ? 30 : 7;
                    book.setFeaturedUntil(java.time.LocalDateTime.now().plusDays(days));
                    book.setBumpedAt(java.time.LocalDateTime.now());
                }
                bookRepository.save(book);
            }
        }
        return "redirect:/admin?tab=revenue&success=transaction_updated";
    }

    // 17. Nạp dữ liệu mẫu giao dịch doanh thu hoa hồng
    @PostMapping("/transactions/seed-demo")
    public String seedDemoTransactions(HttpSession session) {
        if (!isAdmin(session))
            return "redirect:/dang-nhap";

        List<Book> books = bookRepository.findAll();
        List<User> users = userRepository.findAll();
        if (!books.isEmpty() && !users.isEmpty()) {
            User u1 = users.get(0);
            Book b1 = books.get(0);
            b1.setBumpedAt(java.time.LocalDateTime.now());
            bookRepository.save(b1);
            transactionRepository.save(new Transaction(u1, b1, 2000.0, "BUMP_TOP", "TPBank (5694 5888 888)", "SUCCESS",
                    "TOP" + b1.getId() + "-102", "Đẩy top sách: " + b1.getTitle()));

            if (books.size() > 1) {
                Book b2 = books.get(1);
                b2.setIsFeatured(true);
                b2.setFeaturedUntil(java.time.LocalDateTime.now().plusDays(7));
                b2.setBumpedAt(java.time.LocalDateTime.now());
                bookRepository.save(b2);
                transactionRepository.save(new Transaction(u1, b2, 10000.0, "VIP_7DAYS", "TPBank (5694 5888 888)",
                        "SUCCESS", "VIP" + b2.getId() + "-204", "Gói Sách VIP 7 ngày: " + b2.getTitle()));
            }

            if (books.size() > 2) {
                Book b3 = books.get(2);
                transactionRepository.save(new Transaction(users.size() > 1 ? users.get(1) : u1, b3, 2000.0, "BUMP_TOP",
                        "TPBank (5694 5888 888)", "PENDING", "TOP" + b3.getId() + "-308",
                        "Chờ Admin kiểm tra STK TPBank 5694 5888 888"));
            }

            if (books.size() > 3) {
                Book b4 = books.get(3);
                transactionRepository.save(new Transaction(users.size() > 1 ? users.get(1) : u1, b4, 10000.0,
                        "VIP_7DAYS", "TPBank (5694 5888 888)", "PENDING", "VIP" + b4.getId() + "-410",
                        "Chờ Admin kiểm tra chuyển khoản gói VIP 7 ngày"));
            }
        }
        return "redirect:/admin?tab=revenue&success=seed_success";
    }
}
