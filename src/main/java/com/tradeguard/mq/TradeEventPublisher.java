package com.tradeguard.mq;

import com.tradeguard.config.RabbitMqConfig;
import com.tradeguard.entity.LocalMessage;
import com.tradeguard.service.LocalMessageService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.util.concurrent.Executor;

@Slf4j
@Component
public class TradeEventPublisher {
    private final RabbitTemplate rabbitTemplate;
    private final LocalMessageService localMessageService;
    private final Executor mqSendExecutor;

    public TradeEventPublisher(RabbitTemplate rabbitTemplate,
                               LocalMessageService localMessageService,
                               @Qualifier("mqSendExecutor") Executor mqSendExecutor) {
        this.rabbitTemplate = rabbitTemplate;
        this.localMessageService = localMessageService;
        this.mqSendExecutor = mqSendExecutor;
    }

    public void sendAsync(LocalMessage msg){
        mqSendExecutor.execute(() -> sendNow(msg));
    }

    public boolean sendNow(LocalMessage msg){
        try{
            rabbitTemplate.convertAndSend(
                    RabbitMqConfig.TRADE_EXCHANGE,
                    RabbitMqConfig.TRADE_PAID_ROUTING_KEY,
                    msg.getPayload(),
                    amqpMsg->{
                        amqpMsg.getMessageProperties().setMessageId(msg.getMsgId());
                        amqpMsg.getMessageProperties().setDeliveryMode(MessageDeliveryMode.PERSISTENT);
                        return amqpMsg;
                    }
            );
            localMessageService.markSent(msg.getMsgId());
            log.info("支付成功消息发送成功，msgId={}, bizKey={}", msg.getMsgId(), msg.getBizKey());
            return true;
        }catch (Exception e){
            log.error("支付成功消息发送失败，待定时任务补偿，msgId={}, bizKey={}", msg.getMsgId(), msg.getBizKey(), e);
            return false;
        }
    }
}
