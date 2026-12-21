package com.tradeguard.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class AccountCreateRequest {

    @NotNull(message = "userId 不能为空")
    private Long userId;

    /** 初始余额（单位：分），默认 0 */
    @Min(value = 0, message = "初始余额不能小于 0")
    private Long initialBalance = 0L;
}
