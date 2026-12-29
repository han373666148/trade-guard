package com.tradeguard.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tradeguard.common.BizException;
import com.tradeguard.entity.LocalMessage;
import com.tradeguard.entity.TradeOrder;
import com.tradeguard.mapper.LocalMessageMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class LocalMessageService {

    public static final int STATUS_PENDING=0;//待发送
    public static final int STATUS_SENT=1;//已发送
    public static final int STATUS_FAILED=2;//发送失败
    public static final int STATUS_DEAD=3;
    public static final int STATUS_SENDING=4;

    private static final int MAX_RETRY_COUNT = 5;
    private static final int[] RETRY_DELAY_SECONDS = new int[]{10, 30, 120, 600};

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
        msg.setNextRetryTime(now.plusSeconds(10));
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

    /**
     * 看哪些信息需要补发
     * @param limit
     * @return
     */
    public List<LocalMessage> listDueMessages(int limit) {
        return localMessageMapper.selectDueMessages(limit);
    }

    /**
     * 抢占消息
     * @param id
     * @return
     */
    public boolean claimForRetry(Long id) {
        return localMessageMapper.claimForRetry(id) > 0;
    }

    public void handleRetryFailure(LocalMessage msg) {
        int nextRetryCount = msg.getRetryCount() + 1;
        LocalDateTime now = LocalDateTime.now();
        if (nextRetryCount >= MAX_RETRY_COUNT) {
            localMessageMapper.markRetryFailed(msg.getId(), STATUS_DEAD, nextRetryCount, now);
            log.error("本地消息重试达上限，已置为 DEAD 死信态需人工介入，msgId={}, bizKey={}, retryCount={}",
                    msg.getMsgId(), msg.getBizKey(), nextRetryCount);
            return;
        }
        int delayIdx = Math.min(nextRetryCount - 1, RETRY_DELAY_SECONDS.length - 1);
        LocalDateTime nextRetryTime = now.plusSeconds(RETRY_DELAY_SECONDS[delayIdx]);
        localMessageMapper.markRetryFailed(msg.getId(), STATUS_FAILED, nextRetryCount, nextRetryTime);
        log.warn("本地消息补发失败，已安排下次重试，msgId={}, retryCount={}, nextRetryTime={}",
                msg.getMsgId(), nextRetryCount, nextRetryTime);
    }

}
