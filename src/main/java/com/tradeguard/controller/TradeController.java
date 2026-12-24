package com.tradeguard.controller;

import com.tradeguard.common.Result;
import com.tradeguard.dto.TradeCreateRequest;
import com.tradeguard.entity.TradeOrder;
import com.tradeguard.service.TradeService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/trade")
@RequiredArgsConstructor
public class TradeController {

    private final TradeService tradeService;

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
    @PostMapping("/close/{orderNo}")
    public Result<TradeOrder> close(@PathVariable String orderNo) {
        return Result.ok(tradeService.closeOrder(orderNo));
    }

    /**
     * 原路退款
     * @param orderNo
     * @return
     */
    @PostMapping("/refund/{orderNo}")
    public Result<TradeOrder> refund(@PathVariable String orderNo) {
        return Result.ok(tradeService.refundOrder(orderNo));
    }
}
