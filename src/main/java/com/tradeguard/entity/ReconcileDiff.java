package com.tradeguard.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("t_reconcile_diff")
public class ReconcileDiff {

    @TableId(type = IdType.AUTO)
    private Long id;

    private LocalDate reconcileDate;

    private String orderNo;

    /** 1-单边订单 2-单边流水 3-金额不一致 */
    private Integer diffType;

    private Long orderAmount;

    private Long logAmount;

    /** 0-待处理 1-已修复 */
    private Integer status;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}