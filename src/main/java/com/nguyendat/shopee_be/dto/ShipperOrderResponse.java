package com.nguyendat.shopee_be.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;
import java.util.UUID;

// Thông tin đơn shipper cần để đi giao
@Data
public class ShipperOrderResponse {
    private UUID id;
    private String orderNumber;
    private Date orderDate;
    private Date updatedAt;
    private String status;
    private String paymentStatus;
    private String paymentMethod;
    private BigDecimal totalAmount;
    private BigDecimal amountToCollect; // số tiền shipper phải thu của khách
    private String shippingAddress;
    private String notes;
    private String deliveryNote;        // lý do giao thất bại
    private String customerName;
    private String customerPhone;
    private int itemCount;
    private List<Item> items;

    @Data
    public static class Item {
        private String productName;
        private String color;
        private String size;
        private Integer quantity;
        private BigDecimal totalPrice;
        private String thumbnail;
    }
}
