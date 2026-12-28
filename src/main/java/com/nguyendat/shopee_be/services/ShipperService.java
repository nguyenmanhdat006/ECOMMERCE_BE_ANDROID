package com.nguyendat.shopee_be.services;

import com.nguyendat.shopee_be.dto.DeliveryResultRequest;
import com.nguyendat.shopee_be.dto.ShipperOrderResponse;
import com.nguyendat.shopee_be.entities.*;
import com.nguyendat.shopee_be.exceptions.ConflictException;
import com.nguyendat.shopee_be.exceptions.ForbiddenException;
import com.nguyendat.shopee_be.repositories.OrderRepository;
import com.nguyendat.shopee_be.repositories.OrderStatusHistoryRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

// Nghiệp vụ của shipper:
//   SHIPPING (chờ lấy) --nhận đơn--> WAIT_DELIVER (đang giao) --giao xong--> PAID | REFUND
@Service
public class ShipperService {

    // Tab "Đã xong" trên app
    private static final List<OrderStatus> DONE_STATUSES = List.of(OrderStatus.PAID, OrderStatus.REFUND);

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

    // Kho đơn chờ lấy, đơn cũ nhất lên trước (đặt trước giao trước)
    @Transactional(readOnly = true)
    public List<ShipperOrderResponse> getAvailable(int page, int size) {
        PageRequest pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "orderDate"));
        return orderRepository.findByStatusAndShipperIsNull(OrderStatus.SHIPPING, pageable)
                .map(this::toResponse)
                .getContent();
    }

    // Đơn của tôi. group = "delivering" (đang giao) hoặc "done" (đã xong)
    @Transactional(readOnly = true)
    public List<ShipperOrderResponse> getMine(User shipper, String group) {
        List<OrderStatus> statuses = "done".equalsIgnoreCase(group) ? DONE_STATUSES : List.of(OrderStatus.WAIT_DELIVER);
        return orderRepository.findByShipper_IdAndStatusIn(shipper.getId(), statuses,
                        Sort.by(Sort.Direction.DESC, "updatedAt"))
                .stream().map(this::toResponse).toList();
    }

    // Chi tiết: đơn chờ lấy thì ai cũng xem được, đơn đã nhận thì chỉ shipper đó xem
    @Transactional(readOnly = true)
    public ShipperOrderResponse getDetail(User shipper, UUID orderId) {
        Order order = orderService.findById(orderId);
        boolean available = order.getShipper() == null && order.getStatus() == OrderStatus.SHIPPING;
        if (!available) {
            requireMine(order, shipper);
        }
        return toResponse(order);
    }

    // ---------- Nhận đơn ----------

    @Transactional
    public ShipperOrderResponse claim(User shipper, UUID orderId) {
        Order before = orderService.findById(orderId); // 404 nếu không có đơn

        int updated = orderRepository.claim(orderId, shipper, OrderStatus.SHIPPING, OrderStatus.WAIT_DELIVER);
        if (updated == 0) {
            // Câu UPDATE không sửa được dòng nào: người khác nhận trước, hoặc đơn đã đổi trạng thái
            throw new ConflictException(before.getShipper() != null
                    ? "Đơn đã có shipper khác nhận"
                    : "Đơn không còn ở trạng thái chờ lấy");
        }

        saveHistory(before, OrderStatus.SHIPPING, OrderStatus.WAIT_DELIVER, shipper);
        return toResponse(orderService.findById(orderId)); // đọc lại sau UPDATE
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
            // Giao thành công: hoàn thành đơn; COD thì shipper đã thu tiền nên đánh dấu đã thanh toán
            orderService.updateStatus(orderId, OrderStatus.PAID, shipper.getEmail());
            if (order.getPaymentStatus() != PaymentStatus.PAID) {
                orderService.updatePaymentStatus(orderId, PaymentStatus.PAID, shipper.getEmail());
            }
        } else {
            String note = request.getNote() == null ? "" : request.getNote().trim();
            if (note.isEmpty()) {
                throw new IllegalArgumentException("Nhập lý do giao thất bại");
            }
            // Khách không nhận: REFUND, updateStatus tự cộng trả kho
            order.setDeliveryNote(note.length() > 500 ? note.substring(0, 500) : note);
            orderRepository.save(order);
            orderService.updateStatus(orderId, OrderStatus.REFUND, shipper.getEmail());
        }
        return toResponse(orderService.findById(orderId));
    }

    // ---------- Hàm phụ ----------

    private void requireMine(Order order, User shipper) {
        if (order.getShipper() == null || !order.getShipper().getId().equals(shipper.getId())) {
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

    private ShipperOrderResponse toResponse(Order order) {
        List<ShipperOrderResponse.Item> items = order.getOrderItems() == null ? List.of()
                : order.getOrderItems().stream().map(this::toItem).toList();
        int itemCount = items.stream().mapToInt(i -> i.getQuantity() == null ? 0 : i.getQuantity()).sum();
        boolean paid = order.getPaymentStatus() == PaymentStatus.PAID;
        User customer = order.getCustomer();

        return ShipperOrderResponse.builder()
                .id(order.getId())
                .orderNumber(order.getOrderNumber())
                .orderDate(order.getOrderDate())
                .updatedAt(order.getUpdatedAt())
                .status(order.getStatus().name())
                .paymentStatus(order.getPaymentStatus().name())
                .paymentMethod(order.getPaymentMethod())
                .totalAmount(order.getTotalAmount())
                .amountToCollect(paid ? BigDecimal.ZERO : order.getTotalAmount())
                .shippingAddress(order.getShippingAddress())
                .notes(order.getNotes())
                .deliveryNote(order.getDeliveryNote())
                .customerName(customer == null ? null : fullName(customer))
                .customerPhone(customer == null ? null : customer.getPhoneNumber())
                .itemCount(itemCount)
                .items(items)
                .build();
    }

    private ShipperOrderResponse.Item toItem(OrderItem item) {
        Product product = item.getProduct();
        ProductVariant variant = item.getProductVariant();
        String thumbnail = null;
        if (product != null && product.getResources() != null && !product.getResources().isEmpty()) {
            thumbnail = product.getResources().stream()
                    .filter(r -> Boolean.TRUE.equals(r.getIsPrimary()))
                    .findFirst()
                    .orElse(product.getResources().get(0))
                    .getUrl();
        }
        return ShipperOrderResponse.Item.builder()
                .productName(product == null ? null : product.getName())
                .color(variant == null ? null : variant.getColor())
                .size(variant == null ? null : variant.getSize())
                .quantity(item.getQuantity())
                .totalPrice(item.getTotalPrice())
                .thumbnail(thumbnail)
                .build();
    }

    private String fullName(User user) {
        String first = user.getFirstName() == null ? "" : user.getFirstName();
        String last = user.getLastName() == null ? "" : user.getLastName();
        String full = (first + " " + last).trim();
        return full.isEmpty() ? user.getEmail() : full;
    }
}
