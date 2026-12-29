package com.tradeguard.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tradeguard.entity.AccountLog;
import com.tradeguard.entity.TradeOrder;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

public interface TradeOrderMapper extends BaseMapper<TradeOrder> {
    @Update("""
            UPDATE t_trade_order
            SET status=#{toStatus},
                updated_at=NOW()
            WHERE order_no=#{orderNo}
            AND status=#{fromStatus}
            """)
    int updateStatus(@Param("orderNo") String orderNo,
                     @Param("fromStatus") Integer fromStatus,
                     @Param("toStatus") Integer toStatus);

    @Select("""
            SELECT * FROM t_trade_order
            WHERE id>#{lastId}
              AND status IN(1,3)
              AND created_at>=#{startTime}
              AND created_at<#{endTime}
            ORDER BY id ASC
            LIMIT #{limit}
            """)
    List<TradeOrder> selectPaidBatchForReconcile(@Param("lastId") Long lastId,
                                                 @Param("startTime") LocalDateTime startTime,
                                                 @Param("endTime")  LocalDateTime endTime,
                                                 @Param("limit") int limit);


}
