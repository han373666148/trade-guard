package com.tradeguard.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tradeguard.entity.ReconcileDiff;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

public interface ReconcileDiffMapper extends BaseMapper<ReconcileDiff> {

    @Insert("""
            INSERT IGNORE INTO t_reconcile_diff
            (reconcile_date, order_no, diff_type, order_amount, log_amount, status)
            VALUES
            (#{reconcileDate}, #{orderNo}, #{diffType}, #{orderAmount}, #{logAmount}, #{status})
            """)
    int insertIgnore(ReconcileDiff diff);

    @Update("""
            UPDATE t_reconcile_diff
            SET status=1,
                updated_at=NOW()
            WHERE id=#{id}
            AND status=0
            """)
    int markFixed(@Param("id") Long id);
}
