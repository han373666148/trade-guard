package com.tradeguard.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("t_account_log")
public class AccountLog {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 业务单号（配合 changeType 构成唯一索引防重） */
    private String orderNo;

    private Long userId;

    /** 变动类型：1-充值 2-扣款 3-退款 */
    private Integer changeType;

    /** 变动金额（单位：分） */
    private Long amount;

    /** 变动后余额（单位：分） */
    private Long balanceAfter;

    private LocalDateTime createdAt;
}

