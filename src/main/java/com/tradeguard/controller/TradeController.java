package com.tradeguard.controller;

import com.tradeguard.annotation.Idempotent;
import com.tradeguard.common.Result;
import com.tradeguard.dto.TradeCreateRequest;
import com.tradeguard.entity.LocalMessage;
import com.tradeguard.entity.TradeOrder;
import com.tradeguard.service.LocalMessageService;
import com.tradeguard.service.TradeService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/trade")
@RequiredArgsConstructor
public class TradeController {

    private final TradeService tradeService;
    private final LocalMessageService localMessageService;

    /**
     * 创建待支付订单
     * @param req
     * @return
     */
    @PostMapping("/create")
    public Result<TradeOrder> create(@Valid @RequestBody TradeCreateRequest req) {
        return Result.ok(tradeService.createOrder(req));
    }

    /**
     * 支付订单
     * @param orderNo
     * @return
     */
    @Idempotent(prefix = "trade:pay", key = "#orderNo", expireSeconds = 10, message = "订单支付处理中，请勿重复提交")
    @PostMapping("/pay/{orderNo}")
    public Result<TradeOrder> pay(@PathVariable String orderNo) {
        return Result.ok(tradeService.payOrder(orderNo));
    }

    /**
     * 查询订单详情
     * @param orderNo
     * @return
     */
    @GetMapping("/{orderNo}")
    public Result<TradeOrder> getOrder(@PathVariable String orderNo) {
        return Result.ok(tradeService.getByOrderNo(orderNo));
    }

    /**
     *关闭订单
     * @param orderNo
     * @return
     */
    @Idempotent(prefix = "trade:close", key = "#orderNo", expireSeconds = 10, message = "关单请求处理中，请勿重复提交")
    @PostMapping("/close/{orderNo}")
    public Result<TradeOrder> close(@PathVariable String orderNo) {
        return Result.ok(tradeService.closeOrder(orderNo));
    }

    /**
     * 原路退款
     * @param orderNo
     * @return
     */
    @Idempotent(prefix = "trade:refund", key = "#orderNo", expireSeconds = 10, message = "退款请求处理中，请勿重复提交")
    @PostMapping("/refund/{orderNo}")
    public Result<TradeOrder> refund(@PathVariable String orderNo) {
        return Result.ok(tradeService.refundOrder(orderNo));
    }

    /**
     *查询某笔订单关联的本地消息（验收专用）
     * @param orderNo
     * @return
     */
    @GetMapping("/{orderNo}/messages")
    public Result<List<LocalMessage>> getMessages(@PathVariable String orderNo) {
        return Result.ok(localMessageService.listByBizKey(orderNo));
    }
}
