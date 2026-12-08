package com.example.chosachsv.service;

import com.example.chosachsv.entity.Book;
import com.example.chosachsv.entity.CartItem;
import com.example.chosachsv.entity.User;
import com.example.chosachsv.repository.BookRepository;
import com.example.chosachsv.repository.CartItemRepository;
import com.example.chosachsv.repository.UserRepository;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/**
 * Quản lý giỏ hàng cho cả người dùng đã đăng nhập (lưu DB) và khách vãng lai (lưu HttpSession).
 */
@Service
public class CartService {

    public static final String GUEST_CART_SESSION_KEY = "guestCart";

    @Autowired
    private CartItemRepository cartItemRepository;

    @Autowired
    private BookRepository bookRepository;

    @Autowired
    private UserRepository userRepository;

    public static boolean isBookAvailable(Book book) {
        if (book == null) return false;
        return book.getStatus() == null || "available".equalsIgnoreCase(book.getStatus());
    }

    @SuppressWarnings("unchecked")
    private Map<Long, Integer> getOrCreateGuestCart(HttpSession session) {
        Object attr = session.getAttribute(GUEST_CART_SESSION_KEY);
        if (attr instanceof Map) {
            return (Map<Long, Integer>) attr;
        }
        Map<Long, Integer> map = new LinkedHashMap<>();
        session.setAttribute(GUEST_CART_SESSION_KEY, map);
        return map;
    }

    /**
     * Thêm sách vào giỏ hàng. Trả về mã kết quả: "added", "not_found", "unavailable", hoặc "self_book".
     */
    @Transactional
    public String addToCart(Long bookId, int quantity, HttpSession session) {
        Book book = bookRepository.findById(bookId).orElse(null);
        if (book == null) {
            return "not_found";
        }
        if (!isBookAvailable(book)) {
            return "unavailable";
        }

        int qty = Math.max(1, quantity);
        User loggedInUser = (User) session.getAttribute("loggedInUser");
        if (loggedInUser != null) {
            if (book.getUser() != null && book.getUser().getId().equals(loggedInUser.getId())) {
                return "self_book";
            }
            User managedUser = userRepository.findById(loggedInUser.getId()).orElse(loggedInUser);
            Optional<CartItem> existing = cartItemRepository.findByUserIdAndBookId(managedUser.getId(), bookId);
            if (existing.isPresent()) {
                CartItem item = existing.get();
                item.setQuantity(item.getQuantity() + qty);
                cartItemRepository.save(item);
            } else {
                cartItemRepository.save(new CartItem(managedUser, book, qty));
            }
        } else {
            Map<Long, Integer> guestCart = getOrCreateGuestCart(session);
            guestCart.put(bookId, guestCart.getOrDefault(bookId, 0) + qty);
            session.setAttribute(GUEST_CART_SESSION_KEY, guestCart);
        }
        return "added";
    }

    /**
     * Lấy danh sách item hiển thị trong giỏ hàng (lọc bỏ sách không còn tồn tại).
     */
    @Transactional(readOnly = true)
    public List<CartItem> getCartItems(HttpSession session) {
        User loggedInUser = (User) session.getAttribute("loggedInUser");
        if (loggedInUser != null) {
            return cartItemRepository.findByUserIdOrderByCreatedAtDesc(loggedInUser.getId());
        }

        Map<Long, Integer> guestCart = getOrCreateGuestCart(session);
        List<CartItem> items = new ArrayList<>();
        for (Map.Entry<Long, Integer> entry : guestCart.entrySet()) {
            Book book = bookRepository.findById(entry.getKey()).orElse(null);
            if (book != null) {
                CartItem item = new CartItem(null, book, entry.getValue());
                item.setId(book.getId()); // dùng bookId làm id tạm cho thao tác khách vãng lai
                items.add(item);
            }
        }
        return items;
    }

    public int getCartCount(HttpSession session) {
        User loggedInUser = (User) session.getAttribute("loggedInUser");
        if (loggedInUser != null) {
            return cartItemRepository.findByUserIdOrderByCreatedAtDesc(loggedInUser.getId())
                    .stream()
                    .mapToInt(CartItem::getQuantity)
                    .sum();
        }
        Map<Long, Integer> guestCart = getOrCreateGuestCart(session);
        return guestCart.values().stream().mapToInt(Integer::intValue).sum();
    }

    public double calculateTotal(List<CartItem> items) {
        return items.stream()
                .filter(i -> isBookAvailable(i.getBook()))
                .mapToDouble(CartItem::getSubtotal)
                .sum();
    }

    @Transactional
    public void updateQuantity(Long itemIdOrBookId, int quantity, HttpSession session) {
        User loggedInUser = (User) session.getAttribute("loggedInUser");
        if (loggedInUser != null) {
            cartItemRepository.findById(itemIdOrBookId).ifPresent(item -> {
                if (item.getUser().getId().equals(loggedInUser.getId())) {
                    if (quantity <= 0) {
                        cartItemRepository.delete(item);
                    } else {
                        item.setQuantity(quantity);
                        cartItemRepository.save(item);
                    }
                }
            });
        } else {
            Map<Long, Integer> guestCart = getOrCreateGuestCart(session);
            if (quantity <= 0) {
                guestCart.remove(itemIdOrBookId);
            } else if (guestCart.containsKey(itemIdOrBookId)) {
                guestCart.put(itemIdOrBookId, quantity);
            }
            session.setAttribute(GUEST_CART_SESSION_KEY, guestCart);
        }
    }

    @Transactional
    public void removeItem(Long itemIdOrBookId, HttpSession session) {
        User loggedInUser = (User) session.getAttribute("loggedInUser");
        if (loggedInUser != null) {
            cartItemRepository.findById(itemIdOrBookId).ifPresent(item -> {
                if (item.getUser().getId().equals(loggedInUser.getId())) {
                    cartItemRepository.delete(item);
                }
            });
        } else {
            Map<Long, Integer> guestCart = getOrCreateGuestCart(session);
            guestCart.remove(itemIdOrBookId);
            session.setAttribute(GUEST_CART_SESSION_KEY, guestCart);
        }
    }

    @Transactional
    public void clearCart(HttpSession session) {
        User loggedInUser = (User) session.getAttribute("loggedInUser");
        if (loggedInUser != null) {
            cartItemRepository.deleteByUserId(loggedInUser.getId());
        } else {
            session.removeAttribute(GUEST_CART_SESSION_KEY);
        }
    }

    /**
     * Đồng bộ giỏ hàng tạm trong session vào DB khi sinh viên đăng nhập.
     */
    @Transactional
    public void mergeGuestCart(User user, HttpSession session) {
        if (user == null) return;
        Map<Long, Integer> guestCart = getOrCreateGuestCart(session);
        if (guestCart.isEmpty()) return;

        User managedUser = userRepository.findById(user.getId()).orElse(user);
        for (Map.Entry<Long, Integer> entry : guestCart.entrySet()) {
            Book book = bookRepository.findById(entry.getKey()).orElse(null);
            if (book == null || !isBookAvailable(book)) continue;
            if (book.getUser() != null && book.getUser().getId().equals(managedUser.getId())) continue;

            Optional<CartItem> existing = cartItemRepository.findByUserIdAndBookId(managedUser.getId(), book.getId());
            if (existing.isPresent()) {
                CartItem item = existing.get();
                item.setQuantity(item.getQuantity() + entry.getValue());
                cartItemRepository.save(item);
            } else {
                cartItemRepository.save(new CartItem(managedUser, book, entry.getValue()));
            }
        }
        session.removeAttribute(GUEST_CART_SESSION_KEY);
    }
}
