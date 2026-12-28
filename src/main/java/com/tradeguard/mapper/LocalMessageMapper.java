package com.tradeguard.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tradeguard.entity.LocalMessage;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

public interface LocalMessageMapper extends BaseMapper<LocalMessage> {

    @Update("""
            UPDATE t_local_message
            SET status = 1,
                updated_at = NOW()
            WHERE msg_id = #{msgId}
              AND status != 1
            """)
    int markSent(@Param("msgId") String msgId);
}
