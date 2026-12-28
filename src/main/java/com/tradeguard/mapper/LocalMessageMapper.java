package com.tradeguard.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tradeguard.entity.LocalMessage;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

public interface LocalMessageMapper extends BaseMapper<LocalMessage> {

    @Update("""
            UPDATE t_local_message
            SET status = 1,
                updated_at = NOW()
            WHERE msg_id = #{msgId}
              AND status != 1
            """)
    int markSent(@Param("msgId") String msgId);

    @Select("""
            SELECT id, msg_id, biz_key, payload, status, retry_count, next_retry_time, created_at, updated_at
            FROM t_local_message
            WHERE status IN (0, 2)
              AND next_retry_time <= NOW()
            ORDER BY id ASC
            LIMIT #{limit}
            """)
    List<LocalMessage> selectDueMessages(@Param("limit") int limit);

    @Update("""
            UPDATE t_local_message
            SET status = 4,
                updated_at = NOW()
            WHERE id = #{id}
              AND status IN (0, 2)
              AND next_retry_time <= NOW()
            """)
    int claimForRetry(@Param("id") Long id);

    @Update("""
            UPDATE t_local_message
            SET status = #{status},
                retry_count = #{retryCount},
                next_retry_time = #{nextRetryTime},
                updated_at = NOW()
            WHERE id = #{id}
            """)
    int markRetryFailed(@Param("id") Long id,
                        @Param("status") int status,
                        @Param("retryCount") int retryCount,
                        @Param("nextRetryTime") LocalDateTime nextRetryTime);
}