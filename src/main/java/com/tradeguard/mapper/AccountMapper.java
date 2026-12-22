package com.tradeguard.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tradeguard.entity.Account;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

public interface AccountMapper extends BaseMapper<Account> {

    @Update("""
            UPDATE trade_guard.t_account
            SET balance = balance + #{amount},
                version = version + 1,
                updated_at = NOW()
            WHERE user_id = #{userId}
              AND version = #{version}
            """)
    int rechargeWithVersion(@Param("userId") Long userId,
                            @Param("amount") Long amount,
                            @Param("version") Integer version);

    @Update("""
            UPDATE trade_guard.t_account
            SET balance = balance - #{amount},
                version = version + 1,
                updated_at = NOW()
            WHERE user_id = #{userId}
              AND version = #{version}
              AND balance >= #{amount}
            """)
    int deductWithVersion(@Param("userId") Long userId,
                          @Param("amount") Long amount,
                          @Param("version") Integer version);
}
