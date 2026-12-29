package com.tradeguard.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tradeguard.entity.ReconcileDiff;
import org.apache.ibatis.annotations.Insert;

public interface ReconcileDiffMapper extends BaseMapper<ReconcileDiff> {

    @Insert("""
            INSERT IGNORE INTO t_reconcile_diff
            (reconcile_date, order_no, diff_type, order_amount, log_amount, status)
            VALUES
            (#{reconcileDate}, #{orderNo}, #{diffType}, #{orderAmount}, #{logAmount}, #{status})
            """)
    int insertIgnore(ReconcileDiff diff);
}
