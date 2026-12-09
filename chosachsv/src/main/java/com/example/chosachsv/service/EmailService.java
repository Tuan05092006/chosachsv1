package com.example.chosachsv.service;

import com.example.chosachsv.entity.Order;
import com.example.chosachsv.entity.OrderItem;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.CompletableFuture;

@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);

    @Autowired(required = false)
    private JavaMailSender mailSender;

    @Value("${app.contact.admin-email:maivantuan658@gmail.com}")
    private String adminEmail;

    @Value("${spring.mail.username:maivantuan658@gmail.com}")
    private String fromEmail;

    @Value("${spring.mail.password:}")
    private String mailPassword;

    @Value("${app.mail.resend-api-key:}")
    private String resendApiKey;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    private void dispatchEmail(String subject, String textBody) {
        if (resendApiKey != null && !resendApiKey.trim().isEmpty()) {
            if (sendViaResendApi(subject, textBody)) {
                return;
            }
        }
        if (mailSender == null || mailPassword == null || mailPassword.trim().isEmpty()) {
            log.warn("Chưa cấu hình SMTP hoặc Resend API key. Bỏ qua gửi email.");
            return;
        }
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(fromEmail);
        message.setTo(adminEmail);
        message.setSubject(subject);
        message.setText(textBody);
        mailSender.send(message);
    }

    private boolean sendViaResendApi(String subject, String textBody) {
        try {
            String json = "{\"from\":\"Chợ Sách SV <onboarding@resend.dev>\","
                    + "\"to\":[\"" + escapeJson(adminEmail) + "\"],"
                    + "\"subject\":\"" + escapeJson(subject) + "\","
                    + "\"text\":\"" + escapeJson(textBody) + "\"}";
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create("https://api.resend.com/emails"))
                    .timeout(Duration.ofSeconds(10))
                    .header("Authorization", "Bearer " + resendApiKey.trim())
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                log.info(">> Đã gửi email qua Resend HTTPS API tới {}", adminEmail);
                return true;
            }
            log.warn("Resend API trả về HTTP {}: {}", response.statusCode(), response.body());
        } catch (Exception e) {
            log.warn("Lỗi gửi qua Resend API: {}", e.getMessage());
        }
        return false;
    }

    private String escapeJson(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }

    /**
     * Gửi email thông báo hỗ trợ bất đồng bộ tới Gmail quản trị viên (maivantuan658@gmail.com)
     * Đảm bảo không làm nghẽn hoặc lỗi trang web người dùng.
     */
    public void sendContactNotificationAsync(String senderName, String senderContact, String subject, String content) {
        CompletableFuture.runAsync(() -> {
            try {
                log.info("Bắt đầu xử lý gửi email thông báo hỗ trợ từ '{}' tới '{}'", senderName, adminEmail);

                String timeStr = LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss"));
                String emailSubject = "[Chợ Sách SV] Tin nhắn hỗ trợ mới: " + (subject != null ? subject : "Hỗ trợ chung") + " - " + senderName;

                StringBuilder body = new StringBuilder();
                body.append("====================================================\n");
                body.append("📬 THÔNG BÁO TIN NHẮN HỖ TRỢ MỚI - CHỢ SÁCH SINH VIÊN\n");
                body.append("====================================================\n\n");
                body.append("👤 Người gửi: ").append(senderName).append("\n");
                body.append("📞 Liên hệ (Email/SĐT): ").append(senderContact).append("\n");
                body.append("📌 Chủ đề: ").append(subject != null ? subject : "Không có").append("\n");
                body.append("⏰ Thời gian gửi: ").append(timeStr).append("\n\n");
                body.append("----------------------------------------------------\n");
                body.append("📝 NỘI DUNG TIN NHẮN:\n");
                body.append(content).append("\n");
                body.append("----------------------------------------------------\n\n");
                body.append("💡 Ghi chú: Tin nhắn này đã được lưu vào hệ thống Quản trị (Admin).\n");
                body.append("Bạn có thể gọi điện hoặc gửi email phản hồi trực tiếp cho sinh viên theo thông tin trên.");

                dispatchEmail(emailSubject, body.toString());
                log.info(">> Đã xử lý gửi email thông báo hỗ trợ tới {}", adminEmail);

            } catch (Exception e) {
                log.error("Không thể gửi email thông báo tới {}: {}", adminEmail, e.getMessage());
            }
        });
    }

    /**
     * Gửi email thông báo bất đồng bộ khi có đơn đặt hàng sách mới.
     */
    public void sendOrderNotificationAsync(Order order) {
        if (order == null) return;
        CompletableFuture.runAsync(() -> {
            try {
                StringBuilder body = new StringBuilder();
                body.append("====================================================\n");
                body.append("🛒 ĐƠN ĐẶT SÁCH MỚI - CHỢ SÁCH SINH VIÊN\n");
                body.append("====================================================\n\n");
                body.append("Mã đơn: ").append(order.getOrderCode()).append("\n");
                body.append("Người nhận: ").append(order.getReceiverName()).append(" - ").append(order.getReceiverPhone()).append("\n");
                body.append("Hình thức: ").append("SHIP".equals(order.getDeliveryMethod()) ? "Giao tận nơi / KTX" : "Gặp trực tiếp tại trường").append("\n");
                body.append("Địa điểm: ").append(order.getDeliveryLocation()).append("\n");
                body.append("Thanh toán: ").append("BANK_TRANSFER".equals(order.getPaymentMethod()) ? "Chuyển khoản TPBank QR" : "COD khi nhận sách").append("\n");
                body.append("Tổng tiền: ").append(String.format("%,.0f", order.getTotalAmount())).append(" VNĐ\n\n");
                body.append("Danh sách sách:\n");
                for (OrderItem item : order.getItems()) {
                    body.append("- ").append(item.getBookTitle())
                        .append(" (SL: ").append(item.getQuantity())
                        .append(", Giá: ").append(String.format("%,.0f", item.getSubtotal())).append(" đ)\n");
                }

                dispatchEmail("[Chợ Sách SV] Đơn hàng mới " + order.getOrderCode() + " - " + order.getReceiverName(), body.toString());
            } catch (Exception e) {
                log.error("Không thể gửi email thông báo đơn hàng {}: {}", order.getOrderCode(), e.getMessage());
            }
        });
    }

    /**
     * Gửi email thông báo biến động số dư / chuyển khoản thành công về điện thoại Admin.
     */
    public void sendPaymentSuccessNotificationAsync(String serviceTitle, String referenceCode, double amount, String transferContent, String detailText) {
        CompletableFuture.runAsync(() -> {
            try {
                String timeStr = LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss"));
                StringBuilder body = new StringBuilder();
                body.append("====================================================\n");
                body.append("💰 BIẾN ĐỘNG SỐ DƯ - CHUYỂN TIỀN THÀNH CÔNG\n");
                body.append("====================================================\n\n");
                body.append("📌 Dịch vụ: ").append(serviceTitle).append("\n");
                body.append("💵 Số tiền nhận: +").append(String.format("%,.0f", amount)).append(" VNĐ\n");
                body.append("🔖 Mã tham chiếu: ").append(referenceCode).append("\n");
                body.append("📝 Nội dung CK: ").append(transferContent != null ? transferContent : "").append("\n");
                body.append("⏰ Thời gian: ").append(timeStr).append("\n\n");
                if (detailText != null && !detailText.isEmpty()) {
                    body.append("📋 Chi tiết xử lý tự động:\n").append(detailText).append("\n");
                }

                dispatchEmail("[Chợ Sách SV] +" + String.format("%,.0f", amount) + "đ - " + serviceTitle + " (" + referenceCode + ")", body.toString());
                log.info(">> Đã gửi email báo nhận tiền thành công +{}đ tới {}", amount, adminEmail);
            } catch (Exception e) {
                log.error("Không thể gửi email báo nhận tiền {}: {}", referenceCode, e.getMessage());
            }
        });
    }
}
