package com.tradeguard.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class TradeCreateRequest {

    @NotNull(message = "userId 不能为空")
    private Long userId;

    /** 订单金额（单位：分），必须大于 0 */
    @NotNull(message = "amount 不能为空")
    @Min(value = 1, message = "订单金额必须大于 0")
    private Long amount;
}

