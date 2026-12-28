package com.nguyendat.shopee_be.dto;

import lombok.Data;

// success = true: giao thành công. success = false: khách không nhận, note là lý do (bắt buộc)
@Data
public class DeliveryResultRequest {
    private Boolean success;
    private String note;
}
