package com.tradeguard.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tradeguard.entity.AccountLog;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

public interface AccountLogMapper extends BaseMapper<AccountLog> {
    @Select("""
        SELECT * FROM t_account_log
        WHERE id > #{lastId}
          AND change_type = 2
          AND created_at >= #{startTime}
          AND created_at < #{endTime}
        ORDER BY id ASC
        LIMIT #{limit}
        """)
    List<AccountLog> selectDeductBatchForReconcile(@Param("lastId") Long lastId,
                                                   @Param("startTime") LocalDateTime startTime,
                                                   @Param("endTime") LocalDateTime endTime,
                                                   @Param("limit") int limit);

}
