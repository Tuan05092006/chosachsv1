package com.example.chosachsv.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "books")
public class Book {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    @Column(nullable = false, length = 255)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(length = 100)
    private String author;

    @Column(name = "condition_book", length = 20)
    private String conditionBook = "used_good";

    @Column(precision = 10, scale = 0)
    private Double price = 0.0;

    @Column(name = "image_url", length = 255)
    private String imageUrl;

    @Column(length = 20)
    private String status = "available";

    @Column(length = 20)
    private String phone;

    @Column(length = 100)
    private String email;

    @Column(name = "is_featured")
    private Boolean isFeatured = false;

    @Column(name = "featured_until")
    private LocalDateTime featuredUntil;

    @Column(name = "bumped_at")
    private LocalDateTime bumpedAt;

    // Họa hồng nền tảng (8% giá bán, mội thời điểm được admin thu)
    @Column(name = "commission_fee", precision = 10, scale = 0)
    private Double commissionFee = 0.0;

    // Số tiền người bán thực nhận sau khi trừ hoa hồng
    @Column(name = "seller_receives", precision = 10, scale = 0)
    private Double sellerReceives = 0.0;

    @Column(name = "created_at", insertable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", insertable = false, updatable = false)
    private LocalDateTime updatedAt;

    public Book() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public User getUser() {
        return user;
    }

    public void setUser(User user) {
        this.user = user;
    }

    public Category getCategory() {
        return category;
    }

    public void setCategory(Category category) {
        this.category = category;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getAuthor() {
        return author;
    }

    public void setAuthor(String author) {
        this.author = author;
    }

    public String getConditionBook() {
        return conditionBook;
    }

    public void setConditionBook(String conditionBook) {
        this.conditionBook = conditionBook;
    }

    public Double getPrice() {
        return price;
    }

    public void setPrice(Double price) {
        this.price = price;
    }

    public String getImageUrl() {
        return imageUrl;
    }

    public void setImageUrl(String imageUrl) {
        this.imageUrl = imageUrl;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Boolean getIsFeatured() {
        return isFeatured != null && isFeatured;
    }

    public void setIsFeatured(Boolean isFeatured) {
        this.isFeatured = isFeatured;
    }

    public LocalDateTime getFeaturedUntil() {
        return featuredUntil;
    }

    public void setFeaturedUntil(LocalDateTime featuredUntil) {
        this.featuredUntil = featuredUntil;
    }

    public LocalDateTime getBumpedAt() {
        return bumpedAt;
    }

    public void setBumpedAt(LocalDateTime bumpedAt) {
        this.bumpedAt = bumpedAt;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getContactPhone() {
        if (this.phone != null && !this.phone.trim().isEmpty()) {
            return this.phone.trim();
        }
        if (this.user != null && this.user.getPhone() != null && !this.user.getPhone().trim().isEmpty()) {
            return this.user.getPhone().trim();
        }
        return null;
    }

    public String getContactEmail() {
        if (this.email != null && !this.email.trim().isEmpty()) {
            return this.email.trim();
        }
        if (this.user != null && this.user.getEmail() != null && !this.user.getEmail().trim().isEmpty()) {
            return this.user.getEmail().trim();
        }
        return null;
    }

    public Double getCommissionFee() { return commissionFee != null ? commissionFee : 0.0; }
    public void setCommissionFee(Double commissionFee) { this.commissionFee = commissionFee; }

    public Double getSellerReceives() { return sellerReceives != null ? sellerReceives : 0.0; }
    public void setSellerReceives(Double sellerReceives) { this.sellerReceives = sellerReceives; }
}
