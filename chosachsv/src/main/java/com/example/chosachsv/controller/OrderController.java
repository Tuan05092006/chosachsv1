package com.example.chosachsv.controller;

import com.example.chosachsv.entity.Book;
import com.example.chosachsv.entity.CartItem;
import com.example.chosachsv.entity.Order;
import com.example.chosachsv.entity.User;
import com.example.chosachsv.repository.BookRepository;
import com.example.chosachsv.repository.OrderRepository;
import com.example.chosachsv.service.CartService;
import com.example.chosachsv.service.OrderService;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Controller
public class OrderController {

    @Autowired
    private OrderService orderService;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private CartService cartService;

    @Autowired
    private BookRepository bookRepository;

    /**
     * Trang xác nhận đặt hàng (từ giỏ hàng hoặc mua ngay 1 cuốn).
     */
    @GetMapping("/dat-hang")
    public String showCheckout(@RequestParam(value = "bookId", required = false) Long directBookId,
                               HttpSession session,
                               Model model) {
        User loggedInUser = (User) session.getAttribute("loggedInUser");
        if (loggedInUser == null) {
            String target = directBookId != null ? "/dat-hang?bookId=" + directBookId : "/dat-hang";
            session.setAttribute("postLoginRedirect", target);
            return "redirect:/dang-nhap?checkoutRequired=true";
        }

        if (directBookId != null) {
            Book book = bookRepository.findById(directBookId).orElse(null);
            if (book == null) {
                return "redirect:/?error=not_found";
            }
            if (!CartService.isBookAvailable(book)) {
                return "redirect:/sach/" + directBookId + "?cartError=unavailable";
            }
            if (book.getUser() != null && book.getUser().getId().equals(loggedInUser.getId())) {
                return "redirect:/sach/" + directBookId + "?cartError=self_book";
            }
            CartItem singleItem = new CartItem(loggedInUser, book, 1);
            model.addAttribute("checkoutItems", List.of(singleItem));
            model.addAttribute("totalAmount", singleItem.getSubtotal());
            model.addAttribute("directBookId", directBookId);
        } else {
            List<CartItem> cartItems = cartService.getCartItems(session);
            if (cartItems.isEmpty()) {
                return "redirect:/gio-hang?empty=true";
            }
            boolean hasUnavailable = cartItems.stream().anyMatch(i -> !CartService.isBookAvailable(i.getBook()));
            if (hasUnavailable) {
                return "redirect:/gio-hang?unavailable=true";
            }
            model.addAttribute("checkoutItems", cartItems);
            model.addAttribute("totalAmount", cartService.calculateTotal(cartItems));
            model.addAttribute("directBookId", null);
        }

        model.addAttribute("buyer", loggedInUser);
        return "checkout";
    }

    /**
     * Xử lý tạo đơn hàng mới.
     */
    @PostMapping("/dat-hang")
    public String processCheckout(@RequestParam(value = "directBookId", required = false) Long directBookId,
                                  @RequestParam("receiverName") String receiverName,
                                  @RequestParam("receiverPhone") String receiverPhone,
                                  @RequestParam(value = "receiverEmail", required = false) String receiverEmail,
                                  @RequestParam("deliveryMethod") String deliveryMethod,
                                  @RequestParam("deliveryLocation") String deliveryLocation,
                                  @RequestParam("paymentMethod") String paymentMethod,
                                  @RequestParam(value = "note", required = false) String note,
                                  HttpSession session,
                                  Model model) {
        User loggedInUser = (User) session.getAttribute("loggedInUser");
        if (loggedInUser == null) {
            return "redirect:/dang-nhap?checkoutRequired=true";
        }

        try {
            Order order = orderService.placeOrder(
                    loggedInUser,
                    directBookId,
                    1,
                    receiverName,
                    receiverPhone,
                    receiverEmail,
                    deliveryMethod,
                    deliveryLocation,
                    paymentMethod,
                    note
            );
            return "redirect:/don-hang/" + order.getId() + "?created=true";
        } catch (Exception ex) {
            model.addAttribute("error", ex.getMessage());
            model.addAttribute("buyer", loggedInUser);
            model.addAttribute("directBookId", directBookId);
            if (directBookId != null) {
                Book b = bookRepository.findById(directBookId).orElse(null);
                List<CartItem> list = b != null ? List.of(new CartItem(loggedInUser, b, 1)) : List.of();
                model.addAttribute("checkoutItems", list);
                model.addAttribute("totalAmount", cartService.calculateTotal(list));
            } else {
                List<CartItem> list = cartService.getCartItems(session);
                model.addAttribute("checkoutItems", list);
                model.addAttribute("totalAmount", cartService.calculateTotal(list));
            }
            return "checkout";
        }
    }

    /**
     * Danh sách đơn mua & đơn bán của sinh viên đang đăng nhập.
     */
    @GetMapping("/don-hang")
    public String myOrders(@RequestParam(value = "tab", defaultValue = "buying") String tab,
                           HttpSession session,
                           Model model) {
        User loggedInUser = (User) session.getAttribute("loggedInUser");
        if (loggedInUser == null) {
            session.setAttribute("postLoginRedirect", "/don-hang");
            return "redirect:/dang-nhap";
        }

        List<Order> buyOrders = orderRepository.findByBuyerIdOrderByCreatedAtDesc(loggedInUser.getId());
        List<Order> sellOrders = orderRepository.findOrdersBySellerId(loggedInUser.getId());

        model.addAttribute("tab", tab);
        model.addAttribute("buyOrders", buyOrders);
        model.addAttribute("sellOrders", sellOrders);
        model.addAttribute("currentUser", loggedInUser);
        return "orders";
    }

    /**
     * Chi tiết 1 đơn hàng (chỉ người mua, người bán có sách trong đơn, hoặc admin mới xem được).
     */
    @GetMapping("/don-hang/{id}")
    public String orderDetail(@PathVariable("id") Long id, HttpSession session, Model model) {
        User loggedInUser = (User) session.getAttribute("loggedInUser");
        if (loggedInUser == null) {
            session.setAttribute("postLoginRedirect", "/don-hang/" + id);
            return "redirect:/dang-nhap";
        }

        Order order = orderRepository.findById(id).orElse(null);
        if (order == null) {
            return "redirect:/don-hang?error=not_found";
        }

        boolean isBuyer = order.getBuyer() != null && order.getBuyer().getId().equals(loggedInUser.getId());
        boolean isSeller = orderService.isSellerInOrder(order, loggedInUser.getId());
        boolean isAdmin = "admin".equalsIgnoreCase(loggedInUser.getRole());

        if (!isBuyer && !isSeller && !isAdmin) {
            return "redirect:/don-hang?error=forbidden";
        }

        model.addAttribute("order", order);
        model.addAttribute("isBuyer", isBuyer);
        model.addAttribute("isSeller", isSeller);
        model.addAttribute("isAdmin", isAdmin);
        return "order-detail";
    }

    /**
     * Người mua hủy đơn khi đơn vẫn đang chờ xác nhận (PENDING).
     */
    @PostMapping("/don-hang/{id}/huy")
    public String cancelOrder(@PathVariable("id") Long id, HttpSession session) {
        User loggedInUser = (User) session.getAttribute("loggedInUser");
        if (loggedInUser == null) {
            return "redirect:/dang-nhap";
        }

        Order order = orderRepository.findById(id).orElse(null);
        if (order == null) {
            return "redirect:/don-hang?error=not_found";
        }

        boolean isBuyer = order.getBuyer() != null && order.getBuyer().getId().equals(loggedInUser.getId());
        boolean isAdmin = "admin".equalsIgnoreCase(loggedInUser.getRole());
        if (!isBuyer && !isAdmin) {
            return "redirect:/don-hang?error=forbidden";
        }

        if ("PENDING".equalsIgnoreCase(order.getStatus()) || isAdmin) {
            orderService.updateOrderStatus(id, "CANCELLED");
            return "redirect:/don-hang/" + id + "?cancelled=true";
        }
        return "redirect:/don-hang/" + id + "?error=cannot_cancel";
    }

    /**
     * Người bán (hoặc Admin) cập nhật tiến độ giao nhận đơn hàng.
     */
    @PostMapping("/don-hang/{id}/cap-nhat-trang-thai")
    public String updateStatusBySeller(@PathVariable("id") Long id,
                                       @RequestParam("status") String status,
                                       HttpSession session) {
        User loggedInUser = (User) session.getAttribute("loggedInUser");
        if (loggedInUser == null) {
            return "redirect:/dang-nhap";
        }

        Order order = orderRepository.findById(id).orElse(null);
        if (order == null) {
            return "redirect:/don-hang?error=not_found";
        }

        boolean isSeller = orderService.isSellerInOrder(order, loggedInUser.getId());
        boolean isAdmin = "admin".equalsIgnoreCase(loggedInUser.getRole());
        if (!isSeller && !isAdmin) {
            return "redirect:/don-hang?error=forbidden";
        }

        orderService.updateOrderStatus(id, status);
        return "redirect:/don-hang/" + id + "?updated=true";
    }
}
