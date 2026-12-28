package com.nguyendat.shopee_be.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OrderResponse {
    private UUID id;
    private String orderNumber;
    private Date orderDate;
    private BigDecimal totalAmount;
    private String status;
    private String paymentStatus;
    private String paymentMethod;
    private String shippingAddress;
    private String notes;
    private UUID customerId;
    private List<OrderItemResponse> orderItems;
    private String shipperName;
    private String shipperPhone;
    private List<StatusHistory> statusHistory;
    // Full name of the customer who placed the order (computed from User.firstName/lastName)
    private String customerName;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class StatusHistory {
        private String oldStatus;
        private String newStatus;
        private Date createdAt;
    }
}
