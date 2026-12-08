package com.example.chosachsv.controller;

import com.example.chosachsv.entity.CartItem;
import com.example.chosachsv.service.CartService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

@Controller
@RequestMapping("/gio-hang")
public class CartController {

    @Autowired
    private CartService cartService;

    @GetMapping
    public String viewCart(HttpSession session, Model model) {
        List<CartItem> items = cartService.getCartItems(session);
        double totalAmount = cartService.calculateTotal(items);
        boolean hasUnavailable = items.stream().anyMatch(i -> !CartService.isBookAvailable(i.getBook()));

        model.addAttribute("cartItems", items);
        model.addAttribute("totalAmount", totalAmount);
        model.addAttribute("hasUnavailable", hasUnavailable);
        return "cart";
    }

    @PostMapping("/them")
    public String addToCart(@RequestParam("bookId") Long bookId,
                            @RequestParam(value = "quantity", defaultValue = "1") int quantity,
                            @RequestParam(value = "buyNow", defaultValue = "false") boolean buyNow,
                            HttpSession session,
                            HttpServletRequest request) {

        String result = cartService.addToCart(bookId, quantity, session);
        if ("not_found".equals(result)) {
            return "redirect:/?error=not_found";
        }
        if ("unavailable".equals(result) || "self_book".equals(result)) {
            String referer = request.getHeader("Referer");
            if (referer != null && !referer.contains("/gio-hang")) {
                String cleanReferer = referer.replaceAll("([?&])(cartAdded|cartError)=[^&]*&?", "$1").replaceAll("[?&]$", "");
                String sep = cleanReferer.contains("?") ? "&" : "?";
                return "redirect:" + cleanReferer + sep + "cartError=" + result;
            }
            return "redirect:/sach/" + bookId + "?cartError=" + result;
        }

        if (buyNow) {
            return "redirect:/dat-hang";
        }

        String referer = request.getHeader("Referer");
        if (referer != null && !referer.contains("/gio-hang")) {
            String cleanReferer = referer.replaceAll("([?&])(cartAdded|cartError)=[^&]*&?", "$1").replaceAll("[?&]$", "");
            String sep = cleanReferer.contains("?") ? "&" : "?";
            return "redirect:" + cleanReferer + sep + "cartAdded=true";
        }
        return "redirect:/gio-hang?added=true";
    }

    @PostMapping("/cap-nhat")
    public String updateQuantity(@RequestParam("itemId") Long itemId,
                                 @RequestParam("quantity") int quantity,
                                 HttpSession session) {
        cartService.updateQuantity(itemId, quantity, session);
        return "redirect:/gio-hang?updated=true";
    }

    @PostMapping("/xoa")
    public String removeItem(@RequestParam("itemId") Long itemId, HttpSession session) {
        cartService.removeItem(itemId, session);
        return "redirect:/gio-hang?removed=true";
    }

    @PostMapping("/xoa-het")
    public String clearCart(HttpSession session) {
        cartService.clearCart(session);
        return "redirect:/gio-hang?cleared=true";
    }
}
