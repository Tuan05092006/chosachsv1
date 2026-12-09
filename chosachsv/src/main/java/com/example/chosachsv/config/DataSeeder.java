package com.example.chosachsv.config;

import com.example.chosachsv.entity.Category;
import com.example.chosachsv.entity.User;
import com.example.chosachsv.repository.CategoryRepository;
import com.example.chosachsv.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Tự động tạo danh mục cơ bản và tài khoản Admin mặc định nếu CSDL mới (ví dụ TiDB Cloud) đang trống.
 */
@Component
public class DataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private UserRepository userRepository;

    @Value("${app.seed.admin-password:admin123}")
    private String defaultAdminPassword;

    @Override
    public void run(String... args) {
        if (categoryRepository.count() == 0) {
            categoryRepository.saveAll(List.of(
                    new Category(null, "CNTT - Lập trình", "Giáo trình Công nghệ thông tin, lập trình, CSDL, mạng máy tính"),
                    new Category(null, "Kinh tế - Quản trị", "Kinh tế vĩ mô, vi mô, kế toán, quản trị kinh doanh"),
                    new Category(null, "Ngoại ngữ - IELTS", "Sách học tiếng Anh, IELTS, TOEIC, ngoại ngữ chuyên ngành"),
                    new Category(null, "Kỹ thuật - Xây dựng", "Cơ khí, điện tử, tự động hóa, kiến trúc, xây dựng"),
                    new Category(null, "Giáo trình đại cương", "Triết học, Toán cao cấp, Vật lý, Pháp luật đại cương")
            ));
            log.info(">> DataSeeder: Đã khởi tạo 5 danh mục giáo trình mặc định.");
        }

        if (userRepository.count() == 0) {
            User admin = new User(
                    null,
                    "Quản Trị Viên",
                    "admin@chosachsv.edu.vn",
                    defaultAdminPassword,
                    "0868286654",
                    "ADMIN001",
                    "admin",
                    true
            );
            userRepository.save(admin);
            log.info(">> DataSeeder: Đã tạo tài khoản Admin mặc định (admin@chosachsv.edu.vn).");
        }
    }
}
