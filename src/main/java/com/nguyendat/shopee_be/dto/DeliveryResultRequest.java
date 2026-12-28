package com.nguyendat.shopee_be.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

// Kết quả giao hàng shipper gửi lên.
// success = true: giao thành công, đã thu tiền. success = false: khách không nhận, note là lý do (bắt buộc).
@Data
@NoArgsConstructor
@AllArgsConstructor
public class DeliveryResultRequest {
    private Boolean success;
    private String note;
}
