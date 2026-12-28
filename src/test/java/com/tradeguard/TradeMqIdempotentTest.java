package com.tradeguard;

import com.tradeguard.config.RabbitMqConfig;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class TradeMqIdempotentTest {

    @Autowired
    private RabbitTemplate rabbitTemplate;

    @Autowired
    private StringRedisTemplate stringRedisTemplate;

    @Test
    void duplicateMessageShouldBeSkipped() throws InterruptedException {
        String msgId = "MSG_TEST_" + UUID.randomUUID().toString().replace("-", "");
        String payload = String.format(
                "{\"msgId\":\"%s\",\"eventType\":\"TRADE_PAID\",\"orderNo\":\"ORD_TEST_001\",\"userId\":1001,\"amount\":100}",
                msgId
        );

        // 连续投递两条 msgId 完全相同的消息，模拟 RabbitMQ 重复投递
        for (int i = 0; i < 2; i++) {
            rabbitTemplate.convertAndSend(
                    RabbitMqConfig.TRADE_EXCHANGE,
                    RabbitMqConfig.TRADE_PAID_ROUTING_KEY,
                    payload,
                    msg -> {
                        msg.getMessageProperties().setMessageId(msgId);
                        msg.getMessageProperties().setDeliveryMode(MessageDeliveryMode.PERSISTENT);
                        return msg;
                    }
            );
        }

        Thread.sleep(1500L);

        String consumedKey = "mq:consumed:" + msgId;
        try {
            assertTrue(Boolean.TRUE.equals(stringRedisTemplate.hasKey(consumedKey)),
                    "消费完成后 Redis 应记录已消费的 msgId");
        } finally {
            stringRedisTemplate.delete(consumedKey);
        }
    }
}
