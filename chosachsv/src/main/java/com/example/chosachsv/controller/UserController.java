package com.example.chosachsv.controller;

import com.example.chosachsv.entity.User;
import com.example.chosachsv.repository.UserRepository;
import com.example.chosachsv.service.CartService;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class UserController {

    @Autowired
    private UserRepository userRepository; // Gọi "Phụ bếp" lên để chuẩn bị cất dữ liệu

    @Autowired
    private CartService cartService;

    // 1. Hiển thị giao diện Đăng ký khi truy cập web
    @GetMapping("/dang-ky")
    public String showRegisterForm(Model model) {
        model.addAttribute("user", new User()); // Gửi một đối tượng User rỗng xuống giao diện để điền
        return "register"; // Spring Boot sẽ đi tìm file có tên là register.html để hiển thị
    }

    // 2. Xử lý dữ liệu khi người dùng bấm nút "Đăng ký"
    @PostMapping("/dang-ky")
    public String processRegister(User user, Model model) {
        // Kiểm tra xem Email đã tồn tại chưa
        if (user.getEmail() != null && userRepository.existsByEmail(user.getEmail().trim())) {
            model.addAttribute("error", "Email '" + user.getEmail() + "' đã được sử dụng. Vui lòng chọn email khác!");
            model.addAttribute("user", user);
            return "register";
        }

        // Kiểm tra xem Mã sinh viên đã tồn tại chưa
        if (user.getStudentCode() != null && !user.getStudentCode().trim().isEmpty()
                && userRepository.existsByStudentCode(user.getStudentCode().trim())) {
            model.addAttribute("error", "Mã sinh viên '" + user.getStudentCode() + "' đã được đăng ký trước đó!");
            model.addAttribute("user", user);
            return "register";
        }

        try {
            userRepository.save(user); // Lệnh save() tự động tạo câu SQL INSERT INTO...
            return "redirect:/dang-nhap?registered"; // Đăng ký xong thì tự động chuyển hướng sang trang Đăng nhập
        } catch (Exception ex) {
            model.addAttribute("error", "Đăng ký không thành công do thông tin bị trùng lặp hoặc không hợp lệ!");
            model.addAttribute("user", user);
            return "register";
        }
    }

    // 3. Hiển thị giao diện Đăng nhập
    @GetMapping("/dang-nhap")
    public String showLoginForm() {
        return "login"; // Trỏ tới file login.html
    }

    // 4. Xử lý khi người dùng bấm nút "Đăng nhập"
    @PostMapping("/dang-nhap")
    public String processLogin(@RequestParam("email") String email,
                               @RequestParam("password") String password,
                               HttpSession session, 
                               Model model) {
        // Xuống Database tìm User theo Email
        User user = userRepository.findByEmail(email);

        // Kiểm tra xem user có tồn tại và mật khẩu có khớp không
        // Lưu ý: Hiện tại đang so sánh chuỗi thô. Sau bước này tôi sẽ hướng dẫn bạn mã hóa (Hash) mật khẩu sau để bảo mật.
        if (user != null && user.getPassword().equals(password)) {
            
            // Đăng nhập thành công -> Lưu thông tin User vào Session
            session.setAttribute("loggedInUser", user);
            cartService.mergeGuestCart(user, session);

            Object redirectTarget = session.getAttribute("postLoginRedirect");
            if (redirectTarget instanceof String target && !target.isBlank()) {
                session.removeAttribute("postLoginRedirect");
                return "redirect:" + target;
            }
            
            // Chuyển hướng về trang chủ (chúng ta sẽ tạo trang chủ ở bước sau)
            return "redirect:/"; 
        }

        // Nếu sai email hoặc mật khẩu -> Báo lỗi và quay lại trang đăng nhập
        model.addAttribute("error", "Email hoặc mật khẩu không chính xác!");
        return "login";
    }

    // 5. Xử lý Đăng xuất
    @GetMapping("/dang-xuat")
    public String logout(HttpSession session) {
        session.removeAttribute("loggedInUser"); // Xóa session
        return "redirect:/dang-nhap"; // Đẩy về trang đăng nhập
    }
}
