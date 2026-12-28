package com.tradeguard;

import com.tradeguard.dto.AccountCreateRequest;
import com.tradeguard.dto.TradeCreateRequest;
import com.tradeguard.entity.Account;
import com.tradeguard.entity.AccountLog;
import com.tradeguard.entity.TradeOrder;
import com.tradeguard.service.AccountService;
import com.tradeguard.service.TradeService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class TradeConcurrencyTest {

    @Autowired
    private AccountService accountService;

    @Autowired
    private TradeService tradeService;

    /**
     * 场景 1：同一笔订单 20 线程并发支付，只允许成功 1 次
     */
    @Test
    void concurrentPaySameOrder() throws InterruptedException {
        long userId = nextTestUserId();
        createAccount(userId, 1000L);
        TradeOrder order = createOrder(userId, 300L);

        int threadCount = 20;
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger failCount = new AtomicInteger();

        runConcurrently(threadCount, i -> {
            try {
                tradeService.payOrder(order.getOrderNo());
                successCount.incrementAndGet();
            } catch (Exception e) {
                failCount.incrementAndGet();
            }
        });

        Account after = accountService.getByUserId(userId);
        List<AccountLog> logs = accountService.getLogsByUserId(userId);

        assertEquals(1, successCount.get(), "同一订单只能支付成功 1 次");
        assertEquals(threadCount - 1, failCount.get(), "其余并发请求必须失败");
        assertEquals(700L, after.getBalance(), "余额应只扣减 1 次");
        assertEquals(1, logs.size(), "扣款流水只能有 1 条");
    }

    /**
     * 场景 2：同一笔已支付订单 20 线程并发退款，只允许退回 1 次
     */
    @Test
    void concurrentRefundSameOrder() throws InterruptedException {
        long userId = nextTestUserId();
        createAccount(userId, 1000L);
        TradeOrder order = createOrder(userId, 300L);
        tradeService.payOrder(order.getOrderNo());

        int threadCount = 20;
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger failCount = new AtomicInteger();

        runConcurrently(threadCount, i -> {
            try {
                tradeService.refundOrder(order.getOrderNo());
                successCount.incrementAndGet();
            } catch (Exception e) {
                failCount.incrementAndGet();
            }
        });

        Account after = accountService.getByUserId(userId);
        List<AccountLog> logs = accountService.getLogsByUserId(userId);
        long refundLogs = logs.stream().filter(l -> Integer.valueOf(3).equals(l.getChangeType())).count();

        assertEquals(1, successCount.get(), "同一订单只能退款成功 1 次");
        assertEquals(threadCount - 1, failCount.get(), "其余并发退款必须失败");
        assertEquals(1000L, after.getBalance(), "余额应精准退回至 1000");
        assertEquals(1L, refundLogs, "退款流水只能有 1 条");
    }

    /**
     * 场景 3：同一热点账户并发支付 5 笔不同订单，验证乐观锁自旋重试与流水 balance_after 一致性
     */
    @Test
    void concurrentPayHotspotAccount() throws InterruptedException {
        long userId = nextTestUserId();
        createAccount(userId, 1000L);

        int orderCount = 5;
        List<TradeOrder> orders = new ArrayList<>();
        for (int i = 0; i < orderCount; i++) {
            orders.add(createOrder(userId, 100L));
        }

        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger failCount = new AtomicInteger();

        runConcurrently(orderCount, i -> {
            try {
                tradeService.payOrder(orders.get(i).getOrderNo());
                successCount.incrementAndGet();
            } catch (Exception e) {
                failCount.incrementAndGet();
            }
        });

        Account after = accountService.getByUserId(userId);
        List<AccountLog> logs = accountService.getLogsByUserId(userId);
        long expectedBalance = 1000L - successCount.get() * 100L;

        System.out.printf("热点账户并发扣款结果：成功=%d，冲突失败=%d，最终余额=%d%n",
                successCount.get(), failCount.get(), after.getBalance());

        assertTrue(successCount.get() >= 1, "至少应有 1 笔扣款成功");
        assertEquals(orderCount, successCount.get() + failCount.get());
        assertEquals(expectedBalance, after.getBalance(), "账户最终余额必须与成功扣款次数一致");
        assertEquals(successCount.get(), logs.size(), "流水条数必须等于成功笔数");
        assertEquals(expectedBalance, logs.get(0).getBalanceAfter(), "最新流水的 balance_after 必须等于账户余额");
    }

    private void runConcurrently(int threadCount, java.util.function.IntConsumer task) throws InterruptedException {
        ExecutorService pool = Executors.newFixedThreadPool(threadCount);
        CountDownLatch readyLatch = new CountDownLatch(threadCount);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(threadCount);
        try {
            for (int i = 0; i < threadCount; i++) {
                final int index = i;
                pool.submit(() -> {
                    readyLatch.countDown();
                    try {
                        startLatch.await();
                        task.accept(index);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    } finally {
                        doneLatch.countDown();
                    }
                });
            }
            readyLatch.await();
            startLatch.countDown();
            doneLatch.await();
        } finally {
            pool.shutdown();
        }
    }

    private long nextTestUserId() {
        return System.currentTimeMillis() * 1000 + ThreadLocalRandom.current().nextInt(1000);
    }

    private void createAccount(long userId, long initialBalance) {
        AccountCreateRequest req = new AccountCreateRequest();
        req.setUserId(userId);
        req.setInitialBalance(initialBalance);
        accountService.createAccount(req);
    }

    private TradeOrder createOrder(long userId, long amount) {
        TradeCreateRequest req = new TradeCreateRequest();
        req.setUserId(userId);
        req.setAmount(amount);
        return tradeService.createOrder(req);
    }
}