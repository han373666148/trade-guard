package com.tradeguard.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.tradeguard.common.BizException;
import com.tradeguard.entity.AccountLog;
import com.tradeguard.entity.ReconcileDiff;
import com.tradeguard.entity.TradeOrder;
import com.tradeguard.enums.TradeStatusEnum;
import com.tradeguard.mapper.AccountLogMapper;
import com.tradeguard.mapper.ReconcileDiffMapper;
import com.tradeguard.mapper.TradeOrderMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class ReconcileService {

    public static final int DIFF_ORDER_ONLY = 1;
    public static final int DIFF_LOG_ONLY = 2;
    public static final int DIFF_AMOUNT_MISMATCH = 3;

    public static final int STATUS_PENDING = 0;
    public static final int STATUS_FIXED = 1;

    private static final int CHANGE_TYPE_DEDUCT = 2;
    private static final int BATCH_SIZE = 500;
    private static final long SAFE_DELAY_MINUTES = 5L;//现在减5分钟

    private final TradeOrderMapper tradeOrderMapper;
    private final AccountLogMapper accountLogMapper;
    private final ReconcileDiffMapper reconcileDiffMapper;

    public int reconcile(LocalDate reconcileDate) {
        LocalDateTime startTime = reconcileDate.atStartOfDay();
        LocalDateTime dayEnd = reconcileDate.plusDays(1).atStartOfDay();
        LocalDateTime safeCutoff = LocalDateTime.now().minusMinutes(SAFE_DELAY_MINUTES);
        LocalDateTime endTime = dayEnd.isBefore(safeCutoff) ? dayEnd : safeCutoff;

        if (!endTime.isAfter(startTime)) {
            log.info("对账窗口尚未就绪，跳过对账，date={}", reconcileDate);
            return 0;
        }

        int diffCount = 0;
        diffCount += checkOrderToLog(reconcileDate, startTime, endTime);
        diffCount += checkLogToOrder(reconcileDate, startTime, endTime);

        log.info("对账执行完成，date={}，窗口=[{}, {})，新增差异数={}",
                reconcileDate, startTime, endTime, diffCount);
        return diffCount;
    }

    private int checkOrderToLog(LocalDate reconcileDate, LocalDateTime startTime, LocalDateTime endTime) {
        int newDiffs = 0;
        long lastId = 0L;

        while (true) {
            List<TradeOrder> orders = tradeOrderMapper.selectPaidBatchForReconcile(
                    lastId, startTime, endTime, BATCH_SIZE);
            if (orders.isEmpty()) {
                break;
            }

            List<String> orderNos = orders.stream()
                    .map(TradeOrder::getOrderNo)
                    .toList();

            Map<String, AccountLog> logMap = accountLogMapper.selectList(
                    new LambdaQueryWrapper<AccountLog>()
                            .in(AccountLog::getOrderNo, orderNos)
                            .eq(AccountLog::getChangeType, CHANGE_TYPE_DEDUCT)
            ).stream().collect(Collectors.toMap(
                    AccountLog::getOrderNo, Function.identity(), (a, b) -> a));

            for (TradeOrder order : orders) {
                AccountLog accountLog = logMap.get(order.getOrderNo());
                if (accountLog == null) {
                    newDiffs += saveDiff(reconcileDate, order.getOrderNo(),
                            DIFF_ORDER_ONLY, order.getAmount(), 0L);
                } else if (!Objects.equals(order.getAmount(), accountLog.getAmount())) {
                    newDiffs += saveDiff(reconcileDate, order.getOrderNo(),
                            DIFF_AMOUNT_MISMATCH, order.getAmount(), accountLog.getAmount());
                }
            }

            lastId = orders.get(orders.size() - 1).getId();
            if (orders.size() < BATCH_SIZE) {
                break;
            }
        }
        return newDiffs;
    }

    private int checkLogToOrder(LocalDate reconcileDate, LocalDateTime startTime, LocalDateTime endTime) {
        int newDiffs = 0;
        long lastId = 0L;

        while (true) {
            List<AccountLog> logs = accountLogMapper.selectDeductBatchForReconcile(
                    lastId, startTime, endTime, BATCH_SIZE);
            if (logs.isEmpty()) {
                break;
            }

            List<String> orderNos = logs.stream()
                    .map(AccountLog::getOrderNo)
                    .toList();

            Map<String, TradeOrder> orderMap = tradeOrderMapper.selectList(
                    new LambdaQueryWrapper<TradeOrder>()
                            .in(TradeOrder::getOrderNo, orderNos)
            ).stream().collect(Collectors.toMap(
                    TradeOrder::getOrderNo, Function.identity(), (a, b) -> a));

            for (AccountLog accountLog : logs) {
                TradeOrder order = orderMap.get(accountLog.getOrderNo());
                boolean paidOrderExists = order != null && (
                        Objects.equals(order.getStatus(), TradeStatusEnum.PAID.getCode())
                                || Objects.equals(order.getStatus(), TradeStatusEnum.REFUNDED.getCode())
                );
                if (!paidOrderExists) {
                    long orderAmt = order == null ? 0L : order.getAmount();
                    newDiffs += saveDiff(reconcileDate, accountLog.getOrderNo(),
                            DIFF_LOG_ONLY, orderAmt, accountLog.getAmount());
                }
            }

            lastId = logs.get(logs.size() - 1).getId();
            if (logs.size() < BATCH_SIZE) {
                break;
            }
        }
        return newDiffs;
    }

    private int saveDiff(LocalDate reconcileDate, String orderNo, int diffType,
                         long orderAmount, long logAmount) {
        ReconcileDiff diff = new ReconcileDiff();
        diff.setReconcileDate(reconcileDate);
        diff.setOrderNo(orderNo);
        diff.setDiffType(diffType);
        diff.setOrderAmount(orderAmount);
        diff.setLogAmount(logAmount);
        diff.setStatus(STATUS_PENDING);
        return reconcileDiffMapper.insertIgnore(diff);
    }

    public List<ReconcileDiff> listDiffs(LocalDate reconcileDate, Integer status) {
        return reconcileDiffMapper.selectList(
                new LambdaQueryWrapper<ReconcileDiff>()
                        .eq(reconcileDate != null, ReconcileDiff::getReconcileDate, reconcileDate)
                        .eq(status != null, ReconcileDiff::getStatus, status)
                        .orderByDesc(ReconcileDiff::getId)
        );
    }

    public ReconcileDiff fixDiff(Long id) {
        ReconcileDiff diff = reconcileDiffMapper.selectById(id);
        if (diff == null) {
            throw new BizException(404, "对账差异记录不存在");
        }
        int updated = reconcileDiffMapper.markFixed(id);
        if (updated == 0) {
            throw new BizException(409, "该差异记录已修复，请勿重复核销");
        }
        return reconcileDiffMapper.selectById(id);
    }
}