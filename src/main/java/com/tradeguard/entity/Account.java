package com.tradeguard.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("t_account")
public class Account {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    /** 可用余额（单位：分） */
    private Long balance;

    /** 乐观锁版本号 */
    @Version
    private Integer version;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}