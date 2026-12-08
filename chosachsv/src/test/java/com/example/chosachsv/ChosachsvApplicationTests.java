package com.example.chosachsv;

import com.example.chosachsv.entity.Book;
import com.example.chosachsv.entity.User;
import com.example.chosachsv.repository.BookRepository;
import com.example.chosachsv.service.CartService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
class ChosachsvApplicationTests {

	@Autowired
	private WebApplicationContext context;

	@Autowired
	private BookRepository bookRepository;

	private MockMvc mockMvc;

	@BeforeEach
	void setup() {
		this.mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
	}

	@Test
	void contextLoads() {
	}

	@Test
	void cartPageAndNotificationsRenderCleanly() throws Exception {
		MockHttpSession session = new MockHttpSession();

		// 1. Empty cart page renders HTTP 200
		mockMvc.perform(get("/gio-hang").session(session))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("Giỏ Hàng Giáo Trình")));

		// 2. Home page shows cart added alert when ?cartAdded=true
		mockMvc.perform(get("/").param("cartAdded", "true"))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("Đã thêm cuốn sách vào giỏ hàng của bạn")));

		// 3. Adding an available book to guest cart and rendering /gio-hang with items
		Book availableBook = bookRepository.findAll().stream()
				.filter(CartService::isBookAvailable)
				.findFirst()
				.orElse(null);

		if (availableBook != null) {
			mockMvc.perform(post("/gio-hang/them")
							.session(session)
							.param("bookId", String.valueOf(availableBook.getId())))
					.andExpect(status().is3xxRedirection());

			mockMvc.perform(get("/gio-hang").param("added", "true").session(session))
					.andExpect(status().isOk())
					.andExpect(content().string(containsString("Đã thêm sách vào giỏ hàng thành công")))
					.andExpect(content().string(containsString(availableBook.getTitle())));
		}
	}

	@Test
	void checkoutRequiresLoginAndRendersForUser() throws Exception {
		MockHttpSession session = new MockHttpSession();

		mockMvc.perform(get("/dat-hang").session(session))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/dang-nhap?checkoutRequired=true"));

		Book availableBook = bookRepository.findAll().stream()
				.filter(CartService::isBookAvailable)
				.findFirst()
				.orElse(null);

		if (availableBook != null) {
			User mockBuyer = new User();
			mockBuyer.setId(999999L);
			mockBuyer.setName("Sinh Vien Test");
			mockBuyer.setEmail("test@sv.edu.vn");
			mockBuyer.setPhone("0900000000");
			session.setAttribute("loggedInUser", mockBuyer);

			mockMvc.perform(get("/dat-hang")
							.param("bookId", String.valueOf(availableBook.getId()))
							.session(session))
					.andExpect(status().isOk())
					.andExpect(content().string(containsString("Xác Nhận Đặt Mua Sách")));
		}
	}
}
