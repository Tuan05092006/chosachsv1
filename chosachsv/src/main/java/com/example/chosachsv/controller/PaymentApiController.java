package com.example.chosachsv.controller;

import com.example.chosachsv.entity.Book;
import com.example.chosachsv.entity.Order;
import com.example.chosachsv.entity.Transaction;
import com.example.chosachsv.entity.User;
import com.example.chosachsv.repository.BookRepository;
import com.example.chosachsv.repository.OrderRepository;
import com.example.chosachsv.repository.TransactionRepository;
import com.example.chosachsv.service.PaymentWebhookService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * REST API nhận webhook chuyển khoản từ App ngân hàng (SePay, Casso, MacroDroid...)
 * và cung cấp endpoint kiểm tra trạng thái thanh toán theo thời gian thực cho giao diện QR.
 */
@RestController
@RequestMapping("/api/payment")
public class PaymentApiController {

    @Value("${app.payment.webhook-secret:chosachsv-webhook-2026}")
    private String webhookSecret;

    @Autowired
    private PaymentWebhookService paymentWebhookService;

    @Autowired
    private BookRepository bookRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    /**
     * Endpoint nhận webhook từ App bên ngoài (SePay / Casso / MacroDroid / Notification Forwarder).
     * Hỗ trợ xác thực bằng header:
     * - Authorization: Apikey <secret> hoặc Bearer <secret>
     * - X-Webhook-Secret: <secret>
     * - secure-token: <secret> (chuẩn Casso)
     * - hoặc field "secret" trong JSON body / query param ?secret=...
     */
    @PostMapping("/webhook")
    public ResponseEntity<Map<String, Object>> receiveBankWebhook(
            @RequestBody(required = false) Map<String, Object> payload,
            @RequestParam(value = "secret", required = false) String querySecret,
            HttpServletRequest request) {

        String providedSecret = extractSecret(request, payload, querySecret);
        if (webhookSecret != null && !webhookSecret.isBlank() && !webhookSecret.equals(providedSecret)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of(
                    "success", false,
                    "message", "Sai mã bảo mật webhook (secret)."
            ));
        }

        if (payload == null || payload.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of(
                    "success", false,
                    "message", "Thiếu dữ liệu JSON."
            ));
        }

        // Hỗ trợ chuẩn Casso: { "error": 0, "data": [ { "description": "...", "amount": 10000 } ] }
        if (payload.get("data") instanceof List<?> dataList && !dataList.isEmpty()) {
            int processed = 0;
            for (Object item : dataList) {
                if (item instanceof Map<?, ?> itemMap) {
                    String content = firstNonBlank(
                            asString(itemMap.get("description")),
                            asString(itemMap.get("content")),
                            asString(itemMap.get("text"))
                    );
                    double amt = asDouble(itemMap.get("amount"));
                    String ref = asString(itemMap.get("id"));
                    Map<String, Object> res = paymentWebhookService.processTransfer(content, amt, ref, "Casso/App");
                    if (Boolean.TRUE.equals(res.get("matched"))) {
                        processed++;
                    }
                }
            }
            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "processed", processed,
                    "message", "Đã xử lý " + processed + " giao dịch từ webhook."
            ));
        }

        // Hỗ trợ chuẩn SePay / MacroDroid / Notification Forwarder
        String transferType = asString(payload.get("transferType"));
        if ("out".equalsIgnoreCase(transferType)) {
            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "ignored", true,
                    "message", "Bỏ qua giao dịch tiền ra."
            ));
        }

        String content = firstNonBlank(
                asString(payload.get("content")),
                asString(payload.get("description")),
                asString(payload.get("text")),
                asString(payload.get("message")),
                asString(payload.get("body"))
        );
        double amount = firstPositive(
                asDouble(payload.get("transferAmount")),
                asDouble(payload.get("amount"))
        );
        String refCode = firstNonBlank(
                asString(payload.get("referenceCode")),
                asString(payload.get("transactionCode")),
                asString(payload.get("id"))
        );
        String gateway = firstNonBlank(
                asString(payload.get("gateway")),
                asString(payload.get("bank")),
                "TPBank App"
        );

        Map<String, Object> processResult = paymentWebhookService.processTransfer(content, amount, refCode, gateway);
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("success", true);
        response.putAll(processResult);
        return ResponseEntity.ok(response);
    }

    /**
     * Endpoint giả lập App báo chuyển tiền về máy cho Admin test trực tiếp trên Local.
     */
    @PostMapping("/simulate-local")
    public ResponseEntity<Map<String, Object>> simulateLocalTransfer(
            @RequestParam("content") String content,
            @RequestParam(value = "amount", defaultValue = "0") double amount,
            HttpSession session) {
        User currentUser = (User) session.getAttribute("loggedInUser");
        if (currentUser == null || !"admin".equalsIgnoreCase(currentUser.getRole())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of(
                    "success", false,
                    "message", "Chỉ Admin đang đăng nhập mới được dùng nút giả lập local."
            ));
        }

        String refCode = "LOCAL-" + (System.currentTimeMillis() % 100000);
        Map<String, Object> result = paymentWebhookService.processTransfer(content, amount, refCode, "Local Test App");
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", Boolean.TRUE.equals(result.get("matched")));
        body.putAll(result);
        return ResponseEntity.ok(body);
    }

    /**
     * Frontend gọi định kỳ mỗi 3 giây khi đang mở QR để phát hiện chuyển tiền thành công ngay lập tức.
     */
    @GetMapping("/status")
    public ResponseEntity<Map<String, Object>> checkPaymentStatus(
            @RequestParam("type") String type,
            @RequestParam("targetId") Long targetId,
            @RequestParam(value = "since", required = false) Long sinceEpochMs) {

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("paid", false);

        LocalDateTime sinceTime = sinceEpochMs != null && sinceEpochMs > 0
                ? LocalDateTime.ofInstant(Instant.ofEpochMilli(sinceEpochMs), ZoneId.systemDefault()).minusSeconds(2)
                : LocalDateTime.now().minusMinutes(15);

        if ("ORDER".equalsIgnoreCase(type)) {
            Order order = orderRepository.findById(targetId).orElse(null);
            if (order != null && "PAID".equalsIgnoreCase(order.getPaymentStatus())) {
                res.put("paid", true);
                res.put("amount", order.getTotalAmount());
                res.put("message", "Chuyển tiền thành công! Đơn hàng #" + order.getOrderCode() + " đã được xác nhận.");
            }
            return ResponseEntity.ok(res);
        }

        if ("COMMISSION".equalsIgnoreCase(type)) {
            Book book = bookRepository.findById(targetId).orElse(null);
            if (book != null && "available".equalsIgnoreCase(book.getStatus())) {
                res.put("paid", true);
                res.put("amount", book.getCommissionFee());
                res.put("message", "Chuyển tiền thành công! Phí hoa hồng đã được xác nhận và sách đã lên sàn.");
                return ResponseEntity.ok(res);
            }
        }

        List<Transaction> txns = transactionRepository.findAllByOrderByCreatedAtDesc();
        for (Transaction t : txns) {
            if (t.getBook() == null || !t.getBook().getId().equals(targetId)) {
                continue;
            }
            if (!"SUCCESS".equalsIgnoreCase(t.getStatus())) {
                continue;
            }
            if (t.getCreatedAt() != null && t.getCreatedAt().isBefore(sinceTime)) {
                continue;
            }
            if ("BUMP_TOP".equalsIgnoreCase(type) && "BUMP_TOP".equalsIgnoreCase(t.getType())) {
                res.put("paid", true);
                res.put("amount", t.getAmount());
                res.put("message", "Chuyển tiền thành công! Sách của bạn đã được Đẩy Top 1.");
                return ResponseEntity.ok(res);
            }
            if ("VIP".equalsIgnoreCase(type) && t.getType() != null && t.getType().startsWith("VIP")) {
                res.put("paid", true);
                res.put("amount", t.getAmount());
                res.put("message", "Chuyển tiền thành công! Gói Sách VIP Nổi Bật đã được kích hoạt.");
                return ResponseEntity.ok(res);
            }
            if ("COMMISSION".equalsIgnoreCase(type) && t.getType() != null
                    && (t.getType().contains("COMMISSION") || t.getType().contains("HOA_HONG"))) {
                res.put("paid", true);
                res.put("amount", t.getAmount());
                res.put("message", "Chuyển tiền thành công! Sách của bạn đã được duyệt lên sàn.");
                return ResponseEntity.ok(res);
            }
        }

        return ResponseEntity.ok(res);
    }

    private String extractSecret(HttpServletRequest request, Map<String, Object> payload, String querySecret) {
        if (querySecret != null && !querySecret.isBlank()) {
            return querySecret.trim();
        }
        String xSecret = request.getHeader("X-Webhook-Secret");
        if (xSecret != null && !xSecret.isBlank()) {
            return xSecret.trim();
        }
        String secureToken = request.getHeader("secure-token");
        if (secureToken != null && !secureToken.isBlank()) {
            return secureToken.trim();
        }
        String auth = request.getHeader("Authorization");
        if (auth != null && !auth.isBlank()) {
            String trimmed = auth.trim();
            if (trimmed.toLowerCase().startsWith("apikey ")) {
                return trimmed.substring(7).trim();
            }
            if (trimmed.toLowerCase().startsWith("bearer ")) {
                return trimmed.substring(7).trim();
            }
            return trimmed;
        }
        if (payload != null && payload.get("secret") != null) {
            return String.valueOf(payload.get("secret")).trim();
        }
        return "";
    }

    private String asString(Object obj) {
        return obj == null ? "" : String.valueOf(obj).trim();
    }

    private double asDouble(Object obj) {
        if (obj == null) return 0.0;
        if (obj instanceof Number n) return n.doubleValue();
        try {
            String digits = String.valueOf(obj).replaceAll("[^0-9.]", "");
            return digits.isEmpty() ? 0.0 : Double.parseDouble(digits);
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }

    private String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) return v;
        }
        return "";
    }

    private double firstPositive(double... values) {
        for (double v : values) {
            if (v > 0) return v;
        }
        return 0.0;
    }
}
