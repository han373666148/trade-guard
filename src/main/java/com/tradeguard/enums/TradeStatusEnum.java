package com.tradeguard.enums;

import com.tradeguard.common.BizException;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum TradeStatusEnum {

    INIT(0, "待支付"),
    PAID(1, "已支付"),
    CLOSED(2, "已关闭"),
    REFUNDED(3, "已退款");

    private final int code;
    private final String desc;

    public static TradeStatusEnum fromCode(Integer code) {
        if (code == null) {
            throw new BizException(400, "订单状态不能为空");
        }
        for (TradeStatusEnum status : values()) {
            if (status.code == code) {
                return status;
            }
        }
        throw new BizException(400, "未知的订单状态" + code);
    }
    public boolean canTransitTo(TradeStatusEnum target) {
            if (target == null) {
                return false;
            }
            return switch (this) {
                case INIT -> target == PAID || target == CLOSED;
                case PAID -> target == REFUNDED;
                case CLOSED, REFUNDED -> false;
            };
    }
    public void assertCanTransitTo(TradeStatusEnum target){
            if (!canTransitTo(target)) {
                throw new BizException(409,
                        String.format("非法状态流转：订单当前为[%s]，不允许流转到[%s]", this.desc, target.desc));
            }
    }
}
