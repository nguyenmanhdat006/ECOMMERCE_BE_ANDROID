package com.nguyendat.shopee_be.repositories;

import com.nguyendat.shopee_be.entities.OrderStatusHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface OrderStatusHistoryRepository extends JpaRepository<OrderStatusHistory, UUID> {

    void deleteByOrder_Id(UUID orderId);

    List<OrderStatusHistory> findByOrder_IdOrderByCreatedAtAsc(UUID orderId);
}
