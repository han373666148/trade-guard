package com.tradeguard.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tradeguard.entity.TradeOrder;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

public interface TradeOrderMapper extends BaseMapper<TradeOrder> {
    @Update("""
            UPDATE trade_guard.t_trade_order
            SET status=#{toStatus},
                updated_at=NOW()
            WHERE order_no=#{orderNo}
            AND status=#{fromStatus}
            """)
    int updateStatus(@Param("orderNo") String orderNo,
                     @Param("fromStatus") Integer fromStatus,
                     @Param("toStatus") Integer toStatus);
}
