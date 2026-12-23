package com.tradeguard.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.tradeguard.common.BizException;
import com.tradeguard.dto.AccountChangeRequest;
import com.tradeguard.dto.TradeCreateRequest;
import com.tradeguard.entity.TradeOrder;
import com.tradeguard.enums.TradeStatusEnum;
import com.tradeguard.mapper.TradeOrderMapper;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.ThreadLocalRandom;

@Service
@RequiredArgsConstructor
public class TradeService {

    private static final DateTimeFormatter ORDER_NO_TIME_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final TradeOrderMapper tradeOrderMapper;
    private  final AccountService accountService;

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
    @Transactional(rollbackFor = Exception.class)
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

}
