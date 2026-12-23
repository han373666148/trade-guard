package com.tradeguard.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("t_trade_order")
public class TradeOrder {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 全局唯一订单号 */
    private String orderNo;

    private Long userId;

    /** 订单金额（单位：分） */
    private Long amount;

    /** 状态：0-INIT待支付 1-PAID已支付 2-CLOSED已关闭 3-REFUNDED已退款 */
    private Integer status;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}

