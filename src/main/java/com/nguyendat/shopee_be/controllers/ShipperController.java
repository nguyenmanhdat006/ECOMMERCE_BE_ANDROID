package com.nguyendat.shopee_be.controllers;

import com.nguyendat.shopee_be.dto.DeliveryResultRequest;
import com.nguyendat.shopee_be.dto.ShipperOrderResponse;
import com.nguyendat.shopee_be.entities.User;
import com.nguyendat.shopee_be.services.ShipperService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

// Chỉ tài khoản SHIPPER gọi được (chặn trong WebSecurityConfig: /api/shipper/**)
@RestController
@RequestMapping("/api/shipper/orders")
@Tag(name = "Shipper", description = "Shipper nhận đơn và báo kết quả giao")
public class ShipperController {

    private final ShipperService shipperService;

    public ShipperController(ShipperService shipperService) {
        this.shipperService = shipperService;
    }

    @GetMapping("/available")
    @Operation(summary = "Đơn chờ lấy (SHIPPING, chưa có shipper)")
    public ResponseEntity<List<ShipperOrderResponse>> getAvailable(@RequestParam(defaultValue = "0") int page,
                                                                   @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(shipperService.getAvailable(page, size));
    }

    @GetMapping("/mine")
    @Operation(summary = "Đơn của tôi: group=delivering (đang giao) hoặc done (đã xong)")
    public ResponseEntity<List<ShipperOrderResponse>> getMine(@AuthenticationPrincipal User shipper,
                                                              @RequestParam(defaultValue = "delivering") String group) {
        return ResponseEntity.ok(shipperService.getMine(shipper, group));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Chi tiết đơn")
    public ResponseEntity<ShipperOrderResponse> getDetail(@AuthenticationPrincipal User shipper, @PathVariable UUID id) {
        return ResponseEntity.ok(shipperService.getDetail(shipper, id));
    }

    @PostMapping("/{id}/claim")
    @Operation(summary = "Nhận đơn. 409 nếu đã có shipper khác nhận")
    public ResponseEntity<ShipperOrderResponse> claim(@AuthenticationPrincipal User shipper, @PathVariable UUID id) {
        return ResponseEntity.ok(shipperService.claim(shipper, id));
    }

    @PostMapping("/{id}/deliver")
    @Operation(summary = "Báo kết quả giao: success=true (PAID) / false + note (REFUND)")
    public ResponseEntity<ShipperOrderResponse> deliver(@AuthenticationPrincipal User shipper, @PathVariable UUID id,
                                                        @RequestBody DeliveryResultRequest request) {
        return ResponseEntity.ok(shipperService.deliver(shipper, id, request));
    }
}
