package com.nguyendat.shopee_be.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Các trường chủ tài khoản được tự cập nhật. */
public record ProfileRequest(
        @NotNull @Size(max = 100) String firstName,
        @NotNull @Size(max = 100) String lastName,
        @NotNull @Size(max = 32) String phoneNumber) {
}
