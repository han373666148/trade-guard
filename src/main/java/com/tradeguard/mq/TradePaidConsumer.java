package com.tradeguard.mq;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rabbitmq.client.Channel;
import com.tradeguard.config.RabbitMqConfig;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

@Slf4j
@Component
@RequiredArgsConstructor
public class TradePaidConsumer {

    private static final String CONSUMED_KEY_PREFIX = "mq:consumed:";
    private static final Duration CONSUMED_TTL = Duration.ofHours(24);

    private final StringRedisTemplate stringRedisTemplate;
    private final ObjectMapper objectMapper;

    @RabbitListener(queues = RabbitMqConfig.TRADE_PAID_QUEUE)
    public void onTradePaid(Message message, Channel channel) throws IOException {
        long deliveryTag = message.getMessageProperties().getDeliveryTag();
        String payload = new String(message.getBody(), StandardCharsets.UTF_8);
        String msgId = resolveMsgId(message, payload);

        if (!StringUtils.hasText(msgId)) {
            log.error("收到缺少 msgId 的非法消息，直接丢弃，payload={}", payload);
            channel.basicAck(deliveryTag, false);
            return;
        }

        String consumedKey = CONSUMED_KEY_PREFIX + msgId;
        Boolean firstConsume = stringRedisTemplate.opsForValue()
                .setIfAbsent(consumedKey, "1", CONSUMED_TTL);

        if (!Boolean.TRUE.equals(firstConsume)) {
            log.warn("检测到重复消息，幂等跳过，msgId={}", msgId);
            channel.basicAck(deliveryTag, false);
            return;
        }

        try {
            // 模拟下游异步处理（如开通开放平台 API 额度 / 发送支付通知）
            handlePaySuccess(msgId, payload);
            channel.basicAck(deliveryTag, false);
        } catch (Exception e) {
            stringRedisTemplate.delete(consumedKey);
            log.error("消费支付成功消息失败，msgId={}, payload={}", msgId, payload, e);
            channel.basicNack(deliveryTag, false, false);
        }
    }

    private void handlePaySuccess(String msgId, String payload) throws Exception {
        JsonNode node = objectMapper.readTree(payload);
        String orderNo = node.path("orderNo").asText();
        long userId = node.path("userId").asLong();
        long amount = node.path("amount").asLong();
        log.info("下游消费支付成功消息完成，msgId={}, orderNo={}, userId={}, amount(分)={}",
                msgId, orderNo, userId, amount);
    }

    private String resolveMsgId(Message message, String payload) {
        String headerMsgId = message.getMessageProperties().getMessageId();
        if (StringUtils.hasText(headerMsgId)) {
            return headerMsgId;
        }
        try {
            return objectMapper.readTree(payload).path("msgId").asText(null);
        } catch (Exception e) {
            return null;
        }
    }
}