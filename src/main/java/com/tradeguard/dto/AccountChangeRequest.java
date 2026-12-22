package com.tradeguard.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class AccountChangeRequest {

    @NotNull(message = "userId 不能为空")
    private Long userId;

    @NotBlank(message = "orderNo 不能为空")
    private String orderNo;

    /** 变动金额（单位：分），必须大于 0 */
    @NotNull(message = "amount 不能为空")
    @Min(value = 1, message = "变动金额必须大于 0")
    private Long amount;
}
