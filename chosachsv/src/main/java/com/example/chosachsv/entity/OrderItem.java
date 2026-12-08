package com.example.chosachsv.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "order_items")
public class OrderItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "order_id", nullable = false)
    private Order order;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "book_id", columnDefinition = "BIGINT UNSIGNED")
    private Book book;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "seller_id", columnDefinition = "BIGINT UNSIGNED")
    private User seller;

    @Column(name = "book_title", nullable = false, length = 255)
    private String bookTitle;

    @Column(name = "book_author", length = 100)
    private String bookAuthor;

    @Column(name = "book_image_url", length = 255)
    private String bookImageUrl;

    @Column(nullable = false)
    private Double price = 0.0;

    @Column(nullable = false)
    private Integer quantity = 1;

    @Column(nullable = false)
    private Double subtotal = 0.0;

    public OrderItem() {
    }

    public OrderItem(Book book, Integer quantity) {
        this.book = book;
        this.seller = book.getUser();
        this.bookTitle = book.getTitle();
        this.bookAuthor = book.getAuthor();
        this.bookImageUrl = book.getImageUrl();
        this.price = book.getPrice() != null ? book.getPrice() : 0.0;
        this.quantity = quantity != null && quantity > 0 ? quantity : 1;
        this.subtotal = this.price * this.quantity;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Order getOrder() {
        return order;
    }

    public void setOrder(Order order) {
        this.order = order;
    }

    public Book getBook() {
        return book;
    }

    public void setBook(Book book) {
        this.book = book;
    }

    public User getSeller() {
        return seller;
    }

    public void setSeller(User seller) {
        this.seller = seller;
    }

    public String getBookTitle() {
        return bookTitle;
    }

    public void setBookTitle(String bookTitle) {
        this.bookTitle = bookTitle;
    }

    public String getBookAuthor() {
        return bookAuthor;
    }

    public void setBookAuthor(String bookAuthor) {
        this.bookAuthor = bookAuthor;
    }

    public String getBookImageUrl() {
        return bookImageUrl;
    }

    public void setBookImageUrl(String bookImageUrl) {
        this.bookImageUrl = bookImageUrl;
    }

    public Double getPrice() {
        return price != null ? price : 0.0;
    }

    public void setPrice(Double price) {
        this.price = price;
    }

    public Integer getQuantity() {
        return quantity != null ? quantity : 1;
    }

    public void setQuantity(Integer quantity) {
        this.quantity = quantity;
    }

    public Double getSubtotal() {
        return subtotal != null ? subtotal : 0.0;
    }

    public void setSubtotal(Double subtotal) {
        this.subtotal = subtotal;
    }
}
