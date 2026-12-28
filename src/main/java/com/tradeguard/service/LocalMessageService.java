package com.tradeguard.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tradeguard.common.BizException;
import com.tradeguard.entity.LocalMessage;
import com.tradeguard.entity.TradeOrder;
import com.tradeguard.mapper.LocalMessageMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
@RequiredArgsConstructor
public class LocalMessageService {

    public static final int STATUS_PENDING=0;//待发送
    public static final int STATUS_SENT=1;//已发送
    public static final int STATUS_FAILED=2;//发送失败

    private static final DateTimeFormatter TIME_FMT=DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final LocalMessageMapper localMessageMapper;
    private final ObjectMapper objectMapper;

    /**
     * 保存一条「订单支付成功」本地消息（默认加入外层 payOrder 事务，同成功、同回滚）
     */
    public LocalMessage savePaySuccessMessage(TradeOrder order){
        LocalDateTime now = LocalDateTime.now();
        String msgId="MSG"+ UUID.randomUUID().toString().replace("-","");
        Map<String,Object> body=new LinkedHashMap<>();
        body.put("msgId",msgId);
        body.put("eventType","TRADE_PAID");
        body.put("userId", order.getUserId());
        body.put("amount",order.getAmount());
        body.put("orderNo",order.getOrderNo());
        body.put("occurredAt",now.format(TIME_FMT));
        String payload;
        try {
            payload = objectMapper.writeValueAsString(body);
        } catch (JsonProcessingException e) {
            throw new BizException(500, "支付成功消息序列化失败");
        }

        LocalMessage msg = new LocalMessage();
        msg.setMsgId(msgId);
        msg.setBizKey(order.getOrderNo());
        msg.setPayload(payload);
        msg.setStatus(STATUS_PENDING);
        msg.setRetryCount(0);
        msg.setNextRetryTime(now);
        msg.setCreatedAt(now);
        msg.setUpdatedAt(now);

        localMessageMapper.insert(msg);
        return msg;
    }

    /**
     * 按业务单号查询关联消息（验收与排查用）
     */
    public List<LocalMessage> listByBizKey(String bizKey) {
        return localMessageMapper.selectList(
                new LambdaQueryWrapper<LocalMessage>()
                        .eq(LocalMessage::getBizKey,bizKey)
                        .orderByDesc(LocalMessage::getId)
        );
    }

    public void markSent(String msgId) {
        localMessageMapper.markSent(msgId);
    }

}
