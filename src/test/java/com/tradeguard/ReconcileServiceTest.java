package com.tradeguard;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.tradeguard.common.BizException;
import com.tradeguard.entity.AccountLog;
import com.tradeguard.entity.ReconcileDiff;
import com.tradeguard.entity.TradeOrder;
import com.tradeguard.enums.TradeStatusEnum;
import com.tradeguard.mapper.AccountLogMapper;
import com.tradeguard.mapper.ReconcileDiffMapper;
import com.tradeguard.mapper.TradeOrderMapper;
import com.tradeguard.service.ReconcileService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class ReconcileServiceTest {

    private static final LocalDate TEST_DATE = LocalDate.of(2026, 12, 20);
    private static final LocalDateTime TEST_TIME = LocalDateTime.of(2026, 12, 20, 12, 0, 0);
    private static final long TEST_USER_ID = 999001L;

    @Autowired
    private TradeOrderMapper tradeOrderMapper;
    @Autowired
    private AccountLogMapper accountLogMapper;
    @Autowired
    private ReconcileDiffMapper reconcileDiffMapper;
    @Autowired
    private ReconcileService reconcileService;

    @Test
    void reconcileThreeDiffTypesAndIdempotentRerun() {
        String okOrderNo = "REC_TEST_OK";
        String orderOnlyNo = "REC_TEST_ORDER_ONLY";
        String logOnlyNo = "REC_TEST_LOG_ONLY";
        String mismatchNo = "REC_TEST_MISMATCH";
        List<String> allOrderNos = List.of(okOrderNo, orderOnlyNo, logOnlyNo, mismatchNo);

        // 清理上次测试残留数据，保证测试可重复运行
        reconcileDiffMapper.delete(new LambdaQueryWrapper<ReconcileDiff>()
                .eq(ReconcileDiff::getReconcileDate, TEST_DATE)
                .in(ReconcileDiff::getOrderNo, allOrderNos));
        tradeOrderMapper.delete(new LambdaQueryWrapper<TradeOrder>()
                .in(TradeOrder::getOrderNo, allOrderNos));
        accountLogMapper.delete(new LambdaQueryWrapper<AccountLog>()
                .in(AccountLog::getOrderNo, allOrderNos));

        // 1. 正常单：已支付 100 分 + 扣款流水 100 分
        insertOrder(okOrderNo, 100L, TradeStatusEnum.PAID.getCode());
        insertDeductLog(okOrderNo, 100L);

        // 2. 单边订单：已支付 200 分，无扣款流水
        insertOrder(orderOnlyNo, 200L, TradeStatusEnum.PAID.getCode());

        // 3. 单边流水：有扣款流水 300 分，无对应订单
        insertDeductLog(logOnlyNo, 300L);

        // 4. 金额不一致：订单 400 分，流水 350 分
        insertOrder(mismatchNo, 400L, TradeStatusEnum.PAID.getCode());
        insertDeductLog(mismatchNo, 350L);

        // 首次对账：应精准检出 3 条差异
        int firstDiffCount = reconcileService.reconcile(TEST_DATE);
        assertEquals(3, firstDiffCount);

        List<ReconcileDiff> diffs = reconcileService.listDiffs(TEST_DATE, ReconcileService.STATUS_PENDING);
        assertEquals(3, diffs.size());
        Map<String, ReconcileDiff> diffMap = diffs.stream()
                .collect(Collectors.toMap(ReconcileDiff::getOrderNo, Function.identity()));

        ReconcileDiff d1 = diffMap.get(orderOnlyNo);
        assertNotNull(d1);
        assertEquals(ReconcileService.DIFF_ORDER_ONLY, d1.getDiffType());
        assertEquals(200L, d1.getOrderAmount());
        assertEquals(0L, d1.getLogAmount());

        ReconcileDiff d2 = diffMap.get(logOnlyNo);
        assertNotNull(d2);
        assertEquals(ReconcileService.DIFF_LOG_ONLY, d2.getDiffType());
        assertEquals(0L, d2.getOrderAmount());
        assertEquals(300L, d2.getLogAmount());

        ReconcileDiff d3 = diffMap.get(mismatchNo);
        assertNotNull(d3);
        assertEquals(ReconcileService.DIFF_AMOUNT_MISMATCH, d3.getDiffType());
        assertEquals(400L, d3.getOrderAmount());
        assertEquals(350L, d3.getLogAmount());

        // 重跑对账：命中唯一索引幂等跳过，新增差异必须为 0
        int secondDiffCount = reconcileService.reconcile(TEST_DATE);
        assertEquals(0, secondDiffCount);
        assertEquals(3, reconcileService.listDiffs(TEST_DATE, null).size());

        // 核销修复 + 防重复核销
        ReconcileDiff fixed = reconcileService.fixDiff(d1.getId());
        assertEquals(ReconcileService.STATUS_FIXED, fixed.getStatus());
        BizException ex = assertThrows(BizException.class, () -> reconcileService.fixDiff(d1.getId()));
        assertEquals(409, ex.getCode());
    }

    private void insertOrder(String orderNo, long amount, int status) {
        TradeOrder order = new TradeOrder();
        order.setOrderNo(orderNo);
        order.setUserId(TEST_USER_ID);
        order.setAmount(amount);
        order.setStatus(status);
        order.setCreatedAt(TEST_TIME);
        order.setUpdatedAt(TEST_TIME);
        tradeOrderMapper.insert(order);
    }

    private void insertDeductLog(String orderNo, long amount) {
        AccountLog log = new AccountLog();
        log.setOrderNo(orderNo);
        log.setUserId(TEST_USER_ID);
        log.setChangeType(2);
        log.setAmount(amount);
        log.setBalanceAfter(1000L);
        log.setCreatedAt(TEST_TIME);
        accountLogMapper.insert(log);
    }
}