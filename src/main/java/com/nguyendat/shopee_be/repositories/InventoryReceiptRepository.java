package com.nguyendat.shopee_be.repositories;

import com.nguyendat.shopee_be.entities.InventoryReceipt;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface InventoryReceiptRepository extends JpaRepository<InventoryReceipt, UUID> {

    @Query("SELECT r.id FROM InventoryReceipt r ORDER BY r.receiptDate DESC, r.id DESC")
    List<UUID> findPageOfIds(Pageable pageable);

    @Query("SELECT DISTINCT r FROM InventoryReceipt r " +
            "LEFT JOIN FETCH r.inventoryReceiptItems i " +
            "LEFT JOIN FETCH i.product " +
            "LEFT JOIN FETCH i.productVariant " +
            "WHERE r.id IN :ids " +
            "ORDER BY r.receiptDate DESC, r.id DESC")
    List<InventoryReceipt> findDetailsByIds(@Param("ids") List<UUID> ids);

    boolean existsByReceiptNumber(String receiptNumber);
}

