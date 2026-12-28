package com.tradeguard.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.tradeguard.common.BizException;
import com.tradeguard.dto.AccountChangeRequest;
import com.tradeguard.dto.TradeCreateRequest;
import com.tradeguard.entity.LocalMessage;
import com.tradeguard.entity.TradeOrder;
import com.tradeguard.enums.TradeStatusEnum;
import com.tradeguard.mapper.TradeOrderMapper;
import com.tradeguard.mq.TradeEventPublisher;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.ThreadLocalRandom;

@Service
@RequiredArgsConstructor
public class TradeService {

    private static final DateTimeFormatter ORDER_NO_TIME_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final TradeOrderMapper tradeOrderMapper;
    private  final AccountService accountService;

    private final LocalMessageService localMessageService;
    private final TradeEventPublisher tradeEventPublisher;

    /**
     * 1. 创建待支付订单（初始状态：0-INIT）
     * @param req
     * @return
     */
    public TradeOrder createOrder(TradeCreateRequest req) {
        accountService.getByUserId(req.getUserId());
        LocalDateTime now = LocalDateTime.now();
        TradeOrder order = new TradeOrder();
        order.setOrderNo(generateOrderNo(now));
        order.setUserId(req.getUserId());
        order.setAmount(req.getAmount());
        order.setStatus(TradeStatusEnum.INIT.getCode());
        order.setCreatedAt(now);
        order.setUpdatedAt(now);

        tradeOrderMapper.insert(order);
        return order;
    }

    /**
     * 2. 支付订单（状态机校验 + CAS改单 + 联动扣款记流水，全在同一个事务里）
     * @param orderNo
     * @return
     */
    @Transactional(rollbackFor = Exception.class,isolation= Isolation.READ_COMMITTED)
    public TradeOrder payOrder(String orderNo) {
        TradeOrder order=getByOrderNo(orderNo);
        TradeStatusEnum currentStatus=TradeStatusEnum.fromCode(order.getStatus());
        currentStatus.assertCanTransitTo(TradeStatusEnum.PAID);
        int rows=tradeOrderMapper.updateStatus(
          orderNo,
          TradeStatusEnum.INIT.getCode(),
          TradeStatusEnum.PAID.getCode()
        );
        if(rows==0){
            throw new BizException(409,"订单状态已变更，请勿重复支付");
        }
        AccountChangeRequest deductReq=new AccountChangeRequest();
        deductReq.setOrderNo(order.getOrderNo());
        deductReq.setUserId(order.getUserId());
        deductReq.setAmount(order.getAmount());
        accountService.deduct(deductReq);
        LocalMessage msg=localMessageService.savePaySuccessMessage(order);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                tradeEventPublisher.sendAsync(msg);
            }
        });
        return getByOrderNo(orderNo);
    }

    /**
     * 按订单号查询订单
     * @param orderNo
     * @return
     */
    public TradeOrder getByOrderNo(String orderNo) {
        TradeOrder order=tradeOrderMapper.selectOne(
                new LambdaQueryWrapper<TradeOrder>()
                        .eq(TradeOrder::getOrderNo,orderNo)
        );
        if(order==null){
            throw new BizException(404,"订单不存在，orderNo=" + orderNo);
        }
        return order;
    }

    private String generateOrderNo(LocalDateTime now) {
        int random= ThreadLocalRandom.current().nextInt(100000, 1000000);
        return "ORD"+now.format(ORDER_NO_TIME_FMT)+random;
    }

    /**
     * 关闭未支付订单：INIT(0) -> CLOSED(2)（不动钱，单条 CAS 更新即原子操作）
     * @param orderNo
     * @return
     */
    public TradeOrder closeOrder(String orderNo) {
        TradeOrder order=getByOrderNo(orderNo);
        TradeStatusEnum currentStatus=TradeStatusEnum.fromCode(order.getStatus());
        currentStatus.assertCanTransitTo(TradeStatusEnum.CLOSED);
        int row=tradeOrderMapper.updateStatus(
                orderNo,
                TradeStatusEnum.INIT.getCode(),
                TradeStatusEnum.CLOSED.getCode()
        );
        if(row==0){
            throw new BizException(409,"订单状态已变更，无法关闭");
        }
        return getByOrderNo(orderNo);
    }

    /**
     * 原路退款：PAID(1) -> REFUNDED(3) + 联动账户退余额 + 记退款流水（同一事务）
     * @param orderNo
     * @return
     */
    @Transactional(rollbackFor = Exception.class)
    public TradeOrder refundOrder(String orderNo) {
        TradeOrder order = getByOrderNo(orderNo);
        TradeStatusEnum currentStatus = TradeStatusEnum.fromCode(order.getStatus());
        currentStatus.assertCanTransitTo(TradeStatusEnum.REFUNDED);
        int row = tradeOrderMapper.updateStatus(
                orderNo,
                TradeStatusEnum.PAID.getCode(),
                TradeStatusEnum.REFUNDED.getCode()
        );
        if (row == 0) {
            throw new BizException(409, "订单状态已变更，请勿重复退款");
        }
        AccountChangeRequest refundReq=new AccountChangeRequest();
        refundReq.setOrderNo(order.getOrderNo());
        refundReq.setUserId(order.getUserId());
        refundReq.setAmount(order.getAmount());
        accountService.refund(refundReq);
        return getByOrderNo(orderNo);
    }
}
