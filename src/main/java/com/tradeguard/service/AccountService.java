package com.tradeguard.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.tradeguard.common.BizException;
import com.tradeguard.dto.AccountCreateRequest;
import com.tradeguard.entity.Account;
import com.tradeguard.mapper.AccountMapper;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class AccountService {

    private final AccountMapper accountMapper;

    /**
     * 开户
     * @param req
     * @return
     */
    public Account createAccount(@Valid AccountCreateRequest req) {
        Account existing=accountMapper.selectOne(
                new LambdaQueryWrapper<Account>().eq(Account::getUserId,req.getUserId())
        );
        if(existing!=null){
            throw new BizException(409,"该用户已开户，userId="+req.getUserId());
        }
        Account account=new Account();
        account.setUserId(req.getUserId());
        account.setBalance(req.getInitialBalance()!=null?req.getInitialBalance():0L);
        account.setVersion(0);
        LocalDateTime now=LocalDateTime.now();
        account.setCreatedAt(now);
        account.setUpdatedAt(now);
        accountMapper.insert(account);
        return account;
    }

    /**
     * 查询余额
     * @param userId
     * @return
     */
    public Account getByUserId(Long userId) {
        Account account=accountMapper.selectOne(
                new LambdaQueryWrapper<Account>().eq(Account::getUserId,userId)
        );
        if(account==null){
            throw new BizException(404,"账户不存在，userId="+userId);
        }
        return account;
    }
}
