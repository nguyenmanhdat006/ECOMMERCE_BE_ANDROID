package com.nguyendat.shopee_be.repositories;

import com.nguyendat.shopee_be.entities.CategoryType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface CategoryTypeRepository extends JpaRepository<CategoryType, UUID> {
    boolean existsByCategory_IdAndCode(UUID categoryId, String code);

    boolean existsByCategory_IdAndCodeAndIdNot(UUID categoryId, String code, UUID id);
}

