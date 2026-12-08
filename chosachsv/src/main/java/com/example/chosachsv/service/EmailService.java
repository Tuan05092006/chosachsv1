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

    /**
     * Gửi email thông báo hỗ trợ bất đồng bộ tới Gmail quản trị viên (maivantuan658@gmail.com)
     * Đảm bảo không làm nghẽn hoặc lỗi trang web người dùng.
     */
    public void sendContactNotificationAsync(String senderName, String senderContact, String subject, String content) {
        CompletableFuture.runAsync(() -> {
            try {
                log.info("Bắt đầu xử lý gửi email thông báo hỗ trợ từ '{}' tới '{}'", senderName, adminEmail);

                if (mailSender == null) {
                    log.warn("JavaMailSender chưa được khởi tạo. Tin nhắn đã được lưu vào CSDL an toàn.");
                    return;
                }

                if (mailPassword == null || mailPassword.trim().isEmpty()) {
                    log.warn("Chưa cấu hình mật khẩu ứng dụng (GMAIL_APP_PASSWORD) trong application.properties. Tin nhắn đã lưu CSDL an toàn.");
                    return;
                }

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

                SimpleMailMessage message = new SimpleMailMessage();
                message.setFrom(fromEmail);
                message.setTo(adminEmail);
                message.setSubject(emailSubject);
                message.setText(body.toString());

                mailSender.send(message);
                log.info(">> Đã gửi email thông báo hỗ trợ thành công tới {}", adminEmail);

            } catch (Exception e) {
                log.error("Không thể gửi email qua Gmail SMTP ({}) tới {}: {}", fromEmail, adminEmail, e.getMessage());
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
                if (mailSender == null || mailPassword == null || mailPassword.trim().isEmpty()) {
                    return;
                }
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

                SimpleMailMessage message = new SimpleMailMessage();
                message.setFrom(fromEmail);
                message.setTo(adminEmail);
                message.setSubject("[Chợ Sách SV] Đơn hàng mới " + order.getOrderCode() + " - " + order.getReceiverName());
                message.setText(body.toString());
                mailSender.send(message);
            } catch (Exception e) {
                log.error("Không thể gửi email thông báo đơn hàng {}: {}", order.getOrderCode(), e.getMessage());
            }
        });
    }
}
