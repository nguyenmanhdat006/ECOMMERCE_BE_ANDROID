package com.nguyendat.shopee_be.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;
import java.util.UUID;

// Thông tin đơn mà shipper cần để đi giao: địa chỉ, số điện thoại, tiền cần thu, danh sách món.
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ShipperOrderResponse {
    private UUID id;
    private String orderNumber;
    private Date orderDate;
    private Date updatedAt;
    private String status;
    private String paymentStatus;
    private String paymentMethod;
    private BigDecimal totalAmount;
    // Số tiền shipper phải thu: COD chưa trả thì bằng tổng tiền, đã trả online thì 0
    private BigDecimal amountToCollect;
    private String shippingAddress;
    private String notes;
    private String deliveryNote;
    private String customerName;
    private String customerPhone;
    private int itemCount;
    private List<Item> items;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class Item {
        private String productName;
        private String color;
        private String size;
        private Integer quantity;
        private BigDecimal totalPrice;
        private String thumbnail;
    }
}
