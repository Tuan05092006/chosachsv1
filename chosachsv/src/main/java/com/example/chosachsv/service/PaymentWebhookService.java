package com.example.chosachsv.service;

import com.example.chosachsv.entity.Book;
import com.example.chosachsv.entity.Order;
import com.example.chosachsv.entity.Transaction;
import com.example.chosachsv.repository.BookRepository;
import com.example.chosachsv.repository.OrderRepository;
import com.example.chosachsv.repository.TransactionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Xử lý webhook biến động số dư từ app ngân hàng / SePay / Casso / MacroDroid Android.
 */
@Service
public class PaymentWebhookService {

    private static final Logger log = LoggerFactory.getLogger(PaymentWebhookService.class);

    private static final Pattern ORDER_CODE_PATTERN = Pattern.compile("\\bDH\\s*(\\d{4,})\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern COMMISSION_PATTERN = Pattern.compile("\\b(?:HOAHONG|HH)\\s*(\\d+)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern VIP_PATTERN = Pattern.compile("\\bVIP\\s*(\\d+)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern TOP_PATTERN = Pattern.compile("\\bTOP\\s*(\\d+)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern AMOUNT_IN_TEXT_PATTERN = Pattern.compile("\\+\\s*([0-9][0-9.,]{2,})\\s*(?:VND|VNĐ|đ|d)?", Pattern.CASE_INSENSITIVE);

    @Autowired
    private BookRepository bookRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private EmailService emailService;

    /**
     * Phân tích nội dung chuyển khoản và tự động xác nhận thanh toán trong CSDL.
     */
    @Transactional
    public Map<String, Object> processTransfer(String content, double amount, String referenceCode, String gateway) {
        Map<String, Object> result = new LinkedHashMap<>();
        String normalizedContent = content != null ? content.trim() : "";
        double effectiveAmount = amount > 0 ? amount : extractAmountFromText(normalizedContent);

        if (normalizedContent.isEmpty()) {
            result.put("matched", false);
            result.put("message", "Nội dung chuyển khoản trống.");
            return result;
        }

        // 1. Kiểm tra mã đơn hàng (DH...)
        Matcher orderMatcher = ORDER_CODE_PATTERN.matcher(normalizedContent);
        if (orderMatcher.find()) {
            String orderCode = "DH" + orderMatcher.group(1);
            Order order = orderRepository.findByOrderCodeIgnoreCase(orderCode).orElse(null);
            if (order != null) {
                if (effectiveAmount > 0 && effectiveAmount + 1.0 < order.getTotalAmount()) {
                    result.put("matched", false);
                    result.put("message", "Số tiền chuyển (" + effectiveAmount + ") nhỏ hơn tổng đơn " + orderCode);
                    return result;
                }
                order.setPaymentStatus("PAID");
                if ("PENDING".equalsIgnoreCase(order.getStatus())) {
                    order.setStatus("CONFIRMED");
                }
                orderRepository.save(order);

                double notifiedAmount = effectiveAmount > 0 ? effectiveAmount : order.getTotalAmount();
                emailService.sendPaymentSuccessNotificationAsync(
                        "Thanh toán đơn hàng " + orderCode,
                        referenceCode != null ? referenceCode : orderCode,
                        notifiedAmount,
                        normalizedContent,
                        "Đơn hàng #" + orderCode + " đã được đánh dấu ĐÃ THANH TOÁN và tự động XÁC NHẬN."
                );

                result.put("matched", true);
                result.put("targetType", "ORDER");
                result.put("targetId", order.getId());
                result.put("code", orderCode);
                result.put("amount", notifiedAmount);
                result.put("message", "Đã xác nhận thanh toán đơn hàng #" + orderCode + " thành công!");
                return result;
            }
        }

        // 2. Kiểm tra phí hoa hồng 8% (HOAHONG <bookId> / HH <bookId>)
        Matcher commMatcher = COMMISSION_PATTERN.matcher(normalizedContent);
        if (commMatcher.find()) {
            Long bookId = Long.parseLong(commMatcher.group(1));
            return handleCommissionPayment(bookId, effectiveAmount, normalizedContent, referenceCode, gateway);
        }

        // 3. Kiểm tra gói Sách VIP (VIP <bookId>)
        Matcher vipMatcher = VIP_PATTERN.matcher(normalizedContent);
        if (vipMatcher.find()) {
            Long bookId = Long.parseLong(vipMatcher.group(1));
            return handleVipPayment(bookId, effectiveAmount, normalizedContent, referenceCode, gateway);
        }

        // 4. Kiểm tra Đẩy Top (TOP <bookId>)
        Matcher topMatcher = TOP_PATTERN.matcher(normalizedContent);
        if (topMatcher.find()) {
            Long bookId = Long.parseLong(topMatcher.group(1));
            return handleBumpTopPayment(bookId, effectiveAmount, normalizedContent, referenceCode, gateway);
        }

        log.info("Webhook nhận chuyển khoản nhưng không khớp mã dịch vụ nào: content='{}', amount={}", normalizedContent, effectiveAmount);
        result.put("matched", false);
        result.put("message", "Không tìm thấy mã đơn (DH...) hoặc mã sách (HOAHONG/VIP/TOP + ID) trong nội dung: " + normalizedContent);
        return result;
    }

    private Map<String, Object> handleCommissionPayment(Long bookId, double amount, String content, String refCode, String gateway) {
        Map<String, Object> result = new LinkedHashMap<>();
        Book book = bookRepository.findById(bookId).orElse(null);
        if (book == null) {
            result.put("matched", false);
            result.put("message", "Không tìm thấy sách #" + bookId);
            return result;
        }

        double expectedFee = book.getCommissionFee() != null ? book.getCommissionFee() : 0.0;
        if (amount > 0 && expectedFee > 0 && amount + 1.0 < expectedFee) {
            result.put("matched", false);
            result.put("message", "Số tiền hoa hồng chưa đủ (" + amount + " < " + expectedFee + ")");
            return result;
        }

        Transaction txn = findLatestPendingTransaction(bookId, "COMMISSION");
        double finalAmount = amount > 0 ? amount : expectedFee;
        if (txn == null) {
            String code = refCode != null && !refCode.isEmpty() ? refCode : ("HH" + bookId + "-" + (System.currentTimeMillis() % 100000));
            txn = new Transaction(book.getUser(), book, finalAmount, "COMMISSION_8%",
                    gatewayLabel(gateway), "SUCCESS", code, "Tự động duyệt hoa hồng qua app: " + content);
        } else {
            txn.setStatus("SUCCESS");
            txn.setCreatedAt(LocalDateTime.now());
            if (refCode != null && !refCode.isEmpty()) {
                txn.setTransactionCode(refCode);
            }
            txn.setNote("Tự động xác nhận qua app (" + gatewayLabel(gateway) + "): " + content);
        }
        transactionRepository.save(txn);

        book.setStatus("available");
        bookRepository.save(book);

        emailService.sendPaymentSuccessNotificationAsync(
                "Nộp hoa hồng 8% - Sách #" + bookId,
                txn.getTransactionCode(),
                txn.getAmount(),
                content,
                "Sách \"" + book.getTitle() + "\" đã được tự động DUYỆT HIỂN THỊ lên sàn."
        );

        result.put("matched", true);
        result.put("targetType", "COMMISSION");
        result.put("targetId", bookId);
        result.put("amount", txn.getAmount());
        result.put("message", "Đã nhận hoa hồng và tự động duyệt sách #" + bookId + " lên sàn!");
        return result;
    }

    private Map<String, Object> handleVipPayment(Long bookId, double amount, String content, String refCode, String gateway) {
        Map<String, Object> result = new LinkedHashMap<>();
        Book book = bookRepository.findById(bookId).orElse(null);
        if (book == null) {
            result.put("matched", false);
            result.put("message", "Không tìm thấy sách #" + bookId);
            return result;
        }

        if (amount > 0 && amount < 10000.0) {
            result.put("matched", false);
            result.put("message", "Số tiền gói VIP tối thiểu 10.000đ (nhận được " + amount + ")");
            return result;
        }

        Transaction txn = findLatestPendingTransaction(bookId, "VIP");
        int days = (amount >= 30000.0 || (txn != null && "VIP_30DAYS".equalsIgnoreCase(txn.getType()))) ? 30 : 7;
        String type = days >= 30 ? "VIP_30DAYS" : "VIP_7DAYS";
        double finalAmount = amount > 0 ? amount : (days >= 30 ? 30000.0 : 10000.0);

        if (txn == null) {
            String code = refCode != null && !refCode.isEmpty() ? refCode : ("VIP" + bookId + "-" + (System.currentTimeMillis() % 100000));
            txn = new Transaction(book.getUser(), book, finalAmount, type,
                    gatewayLabel(gateway), "SUCCESS", code, "Tự động kích hoạt VIP " + days + " ngày: " + content);
        } else {
            txn.setStatus("SUCCESS");
            txn.setCreatedAt(LocalDateTime.now());
            txn.setType(type);
            txn.setAmount(finalAmount);
            if (refCode != null && !refCode.isEmpty()) {
                txn.setTransactionCode(refCode);
            }
            txn.setNote("Tự động xác nhận VIP " + days + " ngày qua app: " + content);
        }
        transactionRepository.save(txn);

        LocalDateTime now = LocalDateTime.now();
        book.setIsFeatured(true);
        book.setFeaturedUntil(now.plusDays(days));
        book.setBumpedAt(now);
        bookRepository.save(book);

        emailService.sendPaymentSuccessNotificationAsync(
                "Nâng cấp Sách VIP " + days + " ngày - Sách #" + bookId,
                txn.getTransactionCode(),
                txn.getAmount(),
                content,
                "Sách \"" + book.getTitle() + "\" đã được tự động bật huy hiệu VIP " + days + " ngày và ghim Top."
        );

        result.put("matched", true);
        result.put("targetType", "VIP");
        result.put("targetId", bookId);
        result.put("days", days);
        result.put("amount", txn.getAmount());
        result.put("message", "Chuyển tiền thành công! Đã kích hoạt Gói VIP " + days + " ngày cho sách #" + bookId + ".");
        return result;
    }

    private Map<String, Object> handleBumpTopPayment(Long bookId, double amount, String content, String refCode, String gateway) {
        Map<String, Object> result = new LinkedHashMap<>();
        Book book = bookRepository.findById(bookId).orElse(null);
        if (book == null) {
            result.put("matched", false);
            result.put("message", "Không tìm thấy sách #" + bookId);
            return result;
        }

        if (amount > 0 && amount < 2000.0) {
            result.put("matched", false);
            result.put("message", "Số tiền đẩy top tối thiểu 2.000đ (nhận được " + amount + ")");
            return result;
        }

        Transaction txn = findLatestPendingTransaction(bookId, "BUMP_TOP");
        double finalAmount = amount > 0 ? amount : 2000.0;
        if (txn == null) {
            String code = refCode != null && !refCode.isEmpty() ? refCode : ("TOP" + bookId + "-" + (System.currentTimeMillis() % 100000));
            txn = new Transaction(book.getUser(), book, finalAmount, "BUMP_TOP",
                    gatewayLabel(gateway), "SUCCESS", code, "Tự động đẩy top qua app: " + content);
        } else {
            txn.setStatus("SUCCESS");
            txn.setCreatedAt(LocalDateTime.now());
            txn.setAmount(finalAmount);
            if (refCode != null && !refCode.isEmpty()) {
                txn.setTransactionCode(refCode);
            }
            txn.setNote("Tự động xác nhận Đẩy Top qua app: " + content);
        }
        transactionRepository.save(txn);

        book.setBumpedAt(LocalDateTime.now());
        bookRepository.save(book);

        emailService.sendPaymentSuccessNotificationAsync(
                "Đẩy Tin Lên Top - Sách #" + bookId,
                txn.getTransactionCode(),
                txn.getAmount(),
                content,
                "Sách \"" + book.getTitle() + "\" đã được tự động đẩy lên vị trí Top đầu."
        );

        result.put("matched", true);
        result.put("targetType", "BUMP_TOP");
        result.put("targetId", bookId);
        result.put("amount", txn.getAmount());
        result.put("message", "Chuyển tiền thành công! Sách #" + bookId + " đã được đẩy lên Top.");
        return result;
    }

    private Transaction findLatestPendingTransaction(Long bookId, String typePrefix) {
        List<Transaction> all = transactionRepository.findAllByOrderByCreatedAtDesc();
        for (Transaction t : all) {
            if (t.getBook() != null && t.getBook().getId().equals(bookId)
                    && "PENDING".equalsIgnoreCase(t.getStatus())
                    && t.getType() != null) {
                if ("COMMISSION".equals(typePrefix)
                        && (t.getType().contains("COMMISSION") || t.getType().contains("HOA_HONG"))) {
                    return t;
                }
                if ("VIP".equals(typePrefix) && t.getType().startsWith("VIP")) {
                    return t;
                }
                if ("BUMP_TOP".equals(typePrefix) && "BUMP_TOP".equalsIgnoreCase(t.getType())) {
                    return t;
                }
            }
        }
        return null;
    }

    private String gatewayLabel(String gateway) {
        return (gateway != null && !gateway.isBlank()) ? gateway.trim() : "TPBank Webhook";
    }

    public double extractAmountFromText(String text) {
        if (text == null || text.isEmpty()) {
            return 0.0;
        }
        Matcher m = AMOUNT_IN_TEXT_PATTERN.matcher(text);
        if (m.find()) {
            String digitsOnly = m.group(1).replaceAll("[^0-9]", "");
            if (!digitsOnly.isEmpty()) {
                try {
                    return Double.parseDouble(digitsOnly);
                } catch (NumberFormatException ignored) {
                    return 0.0;
                }
            }
        }
        return 0.0;
    }
}
