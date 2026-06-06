package com.cts.MenuService_Management.entity;

import jakarta.persistence.*;
import lombok.Data;
import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;
import lombok.Builder;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.LocalDateTime;

@Entity
@Table(name = "menu_items")
@EntityListeners(AuditingEntityListener.class)
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MenuItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long itemId;

    @Column(name = "menu_name", nullable = false)
    private String name;

    @Column(length = 500)
    private String description;

    @Column(nullable = false)
    private double price;

    @Column(nullable = false)
    private Long restaurantId;

    @Column(nullable = false, length = 10)
    private String pincode;

    @Column(nullable = false)
    private boolean isVeg;

    @Column(length = 100)
    private String cuisineType;

    @Column(nullable = false)
    private boolean available;

    @Column(columnDefinition = "LONGTEXT")
    private String imageUrl;            // base64 data URL or hosted image URL (optional)

    @Column(nullable = false)
    @Builder.Default
    private boolean deleted = false;    // soft-delete flag

    @CreatedDate
    @Column(updatable = false)
    private LocalDateTime createdAt;

    @LastModifiedDate
    private LocalDateTime updatedAt;
}

