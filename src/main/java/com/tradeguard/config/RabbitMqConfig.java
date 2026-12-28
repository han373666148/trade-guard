package com.tradeguard.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;

@Configuration
public class RabbitMqConfig {

    public static final String TRADE_EXCHANGE = "trade.event.exchange";
    public static final String TRADE_PAID_QUEUE = "trade.paid.queue";
    public static final String TRADE_PAID_ROUTING_KEY = "trade.paid";

    @Bean
    public DirectExchange tradeExchange() {
        return new DirectExchange(TRADE_EXCHANGE, true, false);
    }

    @Bean
    public Queue tradePaidQueue() {
        return new Queue(TRADE_PAID_QUEUE, true);
    }

    @Bean
    public Binding tradePaidBinding(Queue tradePaidQueue, DirectExchange tradeExchange) {
        return BindingBuilder.bind(tradePaidQueue).to(tradeExchange).with(TRADE_PAID_ROUTING_KEY);
    }

    @Bean("mqSendExecutor")
    public Executor mqSendExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(200);
        executor.setThreadNamePrefix("mq-send-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.initialize();
        return executor;
    }
}