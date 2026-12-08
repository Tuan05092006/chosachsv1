package com.example.chosachsv.service;

import com.example.chosachsv.entity.*;
import com.example.chosachsv.repository.BookRepository;
import com.example.chosachsv.repository.CartItemRepository;
import com.example.chosachsv.repository.OrderRepository;
import com.example.chosachsv.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;

/**
 * Xử lý nghiệp vụ đặt hàng, hủy đơn và cập nhật trạng thái đơn hàng.
 */
@Service
public class OrderService {

    public static final Set<String> VALID_STATUSES = Set.of(
            "PENDING", "CONFIRMED", "SHIPPING", "COMPLETED", "CANCELLED"
    );

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private BookRepository bookRepository;

    @Autowired
    private CartItemRepository cartItemRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EmailService emailService;

    /**
     * Tạo đơn hàng mới từ giỏ hàng hoặc mua ngay 1 cuốn sách.
     */
    @Transactional
    public Order placeOrder(User sessionUser,
                            Long directBookId,
                            int directQuantity,
                            String receiverName,
                            String receiverPhone,
                            String receiverEmail,
                            String deliveryMethod,
                            String deliveryLocation,
                            String paymentMethod,
                            String note) {

        User buyer = userRepository.findById(sessionUser.getId())
                .orElseThrow(() -> new IllegalStateException("Không tìm thấy tài khoản người mua."));

        Order order = new Order();
        order.setOrderCode("DH" + (System.currentTimeMillis() % 10000000));
        order.setBuyer(buyer);
        order.setReceiverName(receiverName != null && !receiverName.trim().isEmpty() ? receiverName.trim() : buyer.getName());
        order.setReceiverPhone(receiverPhone != null ? receiverPhone.trim() : "");
        order.setReceiverEmail(receiverEmail != null ? receiverEmail.trim() : buyer.getEmail());
        order.setDeliveryMethod("SHIP".equalsIgnoreCase(deliveryMethod) ? "SHIP" : "MEETUP");
        order.setDeliveryLocation(deliveryLocation != null ? deliveryLocation.trim() : "Sảnh Nhà H - Bàn trực CLB Sách");
        order.setPaymentMethod("BANK_TRANSFER".equalsIgnoreCase(paymentMethod) ? "BANK_TRANSFER" : "COD");
        order.setNote(note != null ? note.trim() : null);
        order.setStatus("PENDING");

        double total = 0.0;

        if (directBookId != null) {
            Book book = bookRepository.findById(directBookId)
                    .orElseThrow(() -> new IllegalArgumentException("Cuốn sách không tồn tại."));
            if (!CartService.isBookAvailable(book)) {
                throw new IllegalStateException("Sách \"" + book.getTitle() + "\" hiện không còn sẵn có.");
            }
            if (book.getUser() != null && book.getUser().getId().equals(buyer.getId())) {
                throw new IllegalStateException("Bạn không thể tự đặt mua sách do chính mình đăng bán.");
            }
            int qty = Math.max(1, directQuantity);
            OrderItem item = new OrderItem(book, qty);
            order.addItem(item);
            total += item.getSubtotal();

            book.setStatus("sold");
            bookRepository.save(book);
        } else {
            List<CartItem> cartItems = cartItemRepository.findByUserIdOrderByCreatedAtDesc(buyer.getId());
            if (cartItems.isEmpty()) {
                throw new IllegalStateException("Giỏ hàng của bạn đang trống.");
            }
            for (CartItem ci : cartItems) {
                Book book = ci.getBook();
                if (book == null || !CartService.isBookAvailable(book)) {
                    throw new IllegalStateException("Sách \"" + (book != null ? book.getTitle() : "") + "\" đã được bán hoặc ngừng hiển thị. Vui lòng cập nhật lại giỏ hàng.");
                }
                if (book.getUser() != null && book.getUser().getId().equals(buyer.getId())) {
                    throw new IllegalStateException("Không thể đặt mua sách do chính bạn đăng bán: " + book.getTitle());
                }
                OrderItem item = new OrderItem(book, ci.getQuantity());
                order.addItem(item);
                total += item.getSubtotal();

                book.setStatus("sold");
                bookRepository.save(book);
            }
            cartItemRepository.deleteByUserId(buyer.getId());
        }

        order.setTotalAmount(total);
        Order savedOrder = orderRepository.save(order);

        emailService.sendOrderNotificationAsync(savedOrder);
        return savedOrder;
    }

    /**
     * Cập nhật trạng thái đơn hàng (dành cho Admin hoặc Người bán; Người mua chỉ được hủy khi PENDING).
     */
    @Transactional
    public void updateOrderStatus(Long orderId, String newStatus) {
        if (newStatus == null || !VALID_STATUSES.contains(newStatus.toUpperCase())) {
            throw new IllegalArgumentException("Trạng thái đơn hàng không hợp lệ.");
        }
        String normalized = newStatus.toUpperCase();
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy đơn hàng."));

        String previousStatus = order.getStatus();
        order.setStatus(normalized);
        orderRepository.save(order);

        // Nếu đơn bị hủy từ trạng thái chưa hủy -> khôi phục trạng thái sách về available
        if ("CANCELLED".equals(normalized) && !"CANCELLED".equalsIgnoreCase(previousStatus)) {
            for (OrderItem item : order.getItems()) {
                if (item.getBook() != null && "sold".equalsIgnoreCase(item.getBook().getStatus())) {
                    Book b = item.getBook();
                    b.setStatus("available");
                    bookRepository.save(b);
                }
            }
        }
    }

    public boolean isSellerInOrder(Order order, Long userId) {
        if (order == null || userId == null) return false;
        return order.getItems().stream()
                .anyMatch(item -> item.getSeller() != null && item.getSeller().getId().equals(userId));
    }
}
