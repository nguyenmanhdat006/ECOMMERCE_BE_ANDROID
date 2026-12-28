package com.nguyendat.shopee_be.services;

import com.nguyendat.shopee_be.dto.DeliveryResultRequest;
import com.nguyendat.shopee_be.dto.ShipperOrderResponse;
import com.nguyendat.shopee_be.entities.*;
import com.nguyendat.shopee_be.exceptions.ConflictException;
import com.nguyendat.shopee_be.exceptions.ForbiddenException;
import com.nguyendat.shopee_be.repositories.OrderRepository;
import com.nguyendat.shopee_be.repositories.OrderStatusHistoryRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

// Nghiệp vụ của shipper:
// SHIPPING (chờ lấy) --nhận đơn--> WAIT_DELIVER (đang giao) --báo kết quả--> PAID hoặc REFUND
@Service
public class ShipperService {

    private final OrderRepository orderRepository;
    private final OrderStatusHistoryRepository statusHistoryRepository;
    private final OrderService orderService;

    public ShipperService(OrderRepository orderRepository, OrderStatusHistoryRepository statusHistoryRepository,
                          OrderService orderService) {
        this.orderRepository = orderRepository;
        this.statusHistoryRepository = statusHistoryRepository;
        this.orderService = orderService;
    }

    // ---------- Xem đơn ----------

    // Kho đơn chờ lấy, đơn đặt trước nằm trên
    @Transactional(readOnly = true)
    public List<ShipperOrderResponse> getAvailable(int page, int size) {
        PageRequest pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "orderDate"));
        Page<Order> orders = orderRepository.findByStatusAndShipperIsNull(OrderStatus.SHIPPING, pageable);
        return toResponses(orders.getContent());
    }

    // group = "delivering": đơn đang giao; group = "done": đơn đã xong
    @Transactional(readOnly = true)
    public List<ShipperOrderResponse> getMine(User shipper, String group) {
        List<OrderStatus> statuses = new ArrayList<>();
        if ("done".equalsIgnoreCase(group)) {
            statuses.add(OrderStatus.PAID);
            statuses.add(OrderStatus.REFUND);
        } else {
            statuses.add(OrderStatus.WAIT_DELIVER);
        }
        Sort newestFirst = Sort.by(Sort.Direction.DESC, "updatedAt");
        List<Order> orders = orderRepository.findByShipper_IdAndStatusIn(shipper.getId(), statuses, newestFirst);
        return toResponses(orders);
    }

    // Đơn còn trong kho thì shipper nào cũng xem được; đơn đã nhận thì chỉ người nhận xem được
    @Transactional(readOnly = true)
    public ShipperOrderResponse getDetail(User shipper, UUID orderId) {
        Order order = orderService.findById(orderId);
        boolean inStock = order.getShipper() == null && order.getStatus() == OrderStatus.SHIPPING;
        if (!inStock) {
            requireMine(order, shipper);
        }
        return toResponse(order);
    }

    // ---------- Nhận đơn ----------

    @Transactional
    public ShipperOrderResponse claim(User shipper, UUID orderId) {
        Order order = orderService.findById(orderId);

        // Kiểm tra và ghi trong cùng một câu UPDATE, xem OrderRepository.claim
        int updatedRows = orderRepository.claim(orderId, shipper, OrderStatus.SHIPPING, OrderStatus.WAIT_DELIVER);
        if (updatedRows == 0) {
            if (order.getShipper() != null) {
                throw new ConflictException("Đơn đã có shipper khác nhận");
            }
            throw new ConflictException("Đơn không còn ở trạng thái chờ lấy");
        }

        saveHistory(order, OrderStatus.SHIPPING, OrderStatus.WAIT_DELIVER, shipper);
        Order claimed = orderService.findById(orderId);
        return toResponse(claimed);
    }

    // ---------- Báo kết quả giao ----------

    @Transactional
    public ShipperOrderResponse deliver(User shipper, UUID orderId, DeliveryResultRequest request) {
        if (request == null || request.getSuccess() == null) {
            throw new IllegalArgumentException("Thiếu kết quả giao hàng (success)");
        }
        Order order = orderService.findById(orderId);
        requireMine(order, shipper);
        if (order.getStatus() != OrderStatus.WAIT_DELIVER) {
            throw new ConflictException("Đơn không ở trạng thái đang giao");
        }

        if (request.getSuccess()) {
            // Giao thành công: hoàn thành đơn, COD thì shipper đã thu tiền
            orderService.updateStatus(orderId, OrderStatus.PAID, shipper.getEmail());
            if (order.getPaymentStatus() != PaymentStatus.PAID) {
                orderService.updatePaymentStatus(orderId, PaymentStatus.PAID, shipper.getEmail());
            }
        } else {
            String note = request.getNote();
            if (note == null || note.trim().isEmpty()) {
                throw new IllegalArgumentException("Nhập lý do giao thất bại");
            }
            note = note.trim();
            if (note.length() > 500) {
                note = note.substring(0, 500);
            }
            order.setDeliveryNote(note);
            orderRepository.save(order);
            // Khách không nhận: updateStatus tự cộng trả kho
            orderService.updateStatus(orderId, OrderStatus.REFUND, shipper.getEmail());
        }

        Order updated = orderService.findById(orderId);
        return toResponse(updated);
    }

    // ---------- Hàm phụ ----------

    private void requireMine(Order order, User shipper) {
        User owner = order.getShipper();
        if (owner == null || !owner.getId().equals(shipper.getId())) {
            throw new ForbiddenException("Đơn này không phải của bạn");
        }
    }

    private void saveHistory(Order order, OrderStatus oldStatus, OrderStatus newStatus, User shipper) {
        OrderStatusHistory history = new OrderStatusHistory();
        history.setOrder(order);
        history.setOldStatus(oldStatus);
        history.setNewStatus(newStatus);
        history.setChangedBy(shipper.getEmail());
        statusHistoryRepository.save(history);
    }

    private List<ShipperOrderResponse> toResponses(List<Order> orders) {
        List<ShipperOrderResponse> result = new ArrayList<>();
        for (Order order : orders) {
            result.add(toResponse(order));
        }
        return result;
    }

    private ShipperOrderResponse toResponse(Order order) {
        List<ShipperOrderResponse.Item> items = new ArrayList<>();
        int itemCount = 0;
        if (order.getOrderItems() != null) {
            for (OrderItem orderItem : order.getOrderItems()) {
                items.add(toItem(orderItem));
                if (orderItem.getQuantity() != null) {
                    itemCount += orderItem.getQuantity();
                }
            }
        }

        // COD chưa trả thì shipper thu đủ tổng tiền, đã trả online thì không thu
        BigDecimal amountToCollect = order.getTotalAmount();
        if (order.getPaymentStatus() == PaymentStatus.PAID) {
            amountToCollect = BigDecimal.ZERO;
        }

        ShipperOrderResponse response = new ShipperOrderResponse();
        response.setId(order.getId());
        response.setOrderNumber(order.getOrderNumber());
        response.setOrderDate(order.getOrderDate());
        response.setUpdatedAt(order.getUpdatedAt());
        response.setStatus(order.getStatus().name());
        response.setPaymentStatus(order.getPaymentStatus().name());
        response.setPaymentMethod(order.getPaymentMethod());
        response.setTotalAmount(order.getTotalAmount());
        response.setAmountToCollect(amountToCollect);
        response.setShippingAddress(order.getShippingAddress());
        response.setNotes(order.getNotes());
        response.setDeliveryNote(order.getDeliveryNote());
        response.setItemCount(itemCount);
        response.setItems(items);

        User customer = order.getCustomer();
        if (customer != null) {
            response.setCustomerName(fullName(customer));
            response.setCustomerPhone(customer.getPhoneNumber());
        }
        return response;
    }

    private ShipperOrderResponse.Item toItem(OrderItem orderItem) {
        ShipperOrderResponse.Item item = new ShipperOrderResponse.Item();
        item.setQuantity(orderItem.getQuantity());
        item.setTotalPrice(orderItem.getTotalPrice());

        Product product = orderItem.getProduct();
        if (product != null) {
            item.setProductName(product.getName());
            item.setThumbnail(thumbnailOf(product));
        }
        ProductVariant variant = orderItem.getProductVariant();
        if (variant != null) {
            item.setColor(variant.getColor());
            item.setSize(variant.getSize());
        }
        return item;
    }

    // Ảnh chính của sản phẩm; không có ảnh chính thì lấy ảnh đầu tiên
    private String thumbnailOf(Product product) {
        List<Resources> images = product.getResources();
        if (images == null || images.isEmpty()) {
            return null;
        }
        for (Resources image : images) {
            if (Boolean.TRUE.equals(image.getIsPrimary())) {
                return image.getUrl();
            }
        }
        return images.get(0).getUrl();
    }

    private String fullName(User user) {
        String first = user.getFirstName() == null ? "" : user.getFirstName();
        String last = user.getLastName() == null ? "" : user.getLastName();
        String full = (first + " " + last).trim();
        if (full.isEmpty()) {
            return user.getEmail();
        }
        return full;
    }
}
