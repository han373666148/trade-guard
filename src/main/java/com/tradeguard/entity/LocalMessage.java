package com.tradeguard.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("t_local_message")
public class LocalMessage {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 消息唯一 ID（uk_msg_id 唯一索引） */
    private String msgId;

    /** 关联业务单号（此处为订单号 orderNo） */
    private String bizKey;

    /** 消息体 JSON */
    private String payload;

    /** 状态：0-待发送 1-已发送 2-发送失败 */
    private Integer status;

    /** 重试次数 */
    private Integer retryCount;

    /** 下次重试时间（配合 status 建了联合索引，供定时任务扫表） */
    private LocalDateTime nextRetryTime;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
