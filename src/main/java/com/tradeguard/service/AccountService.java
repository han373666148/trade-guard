package com.tradeguard.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.tradeguard.common.BizException;
import com.tradeguard.dto.AccountChangeRequest;
import com.tradeguard.dto.AccountCreateRequest;
import com.tradeguard.entity.Account;
import com.tradeguard.entity.AccountLog;
import com.tradeguard.mapper.AccountLogMapper;
import com.tradeguard.mapper.AccountMapper;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AccountService {

    private static final int CHANGE_TYPE_RECHARGE = 1;
    private static final int CHANGE_TYPE_DEDUCT = 2;
    private static final int CHANGE_TYPE_REFUND = 3;

    private final AccountMapper accountMapper;
    private final AccountLogMapper accountLogMapper;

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

    /**
     * 充值（乐观锁+同事务记流水）
     * @param req
     * @return
     */
    @Transactional(rollbackFor = Exception.class)
    public Account recharge(AccountChangeRequest req) {
        Account account=getByUserId(req.getUserId());
        int rows=accountMapper.rechargeWithVersion(
          req.getUserId(),req.getAmount(),account.getVersion()
        );
        if(rows==0){
            throw new BizException(409,"并发充值冲突，请重试");
        }
        long balanceAfter=account.getBalance()+req.getAmount();
        saveLog(req.getOrderNo(),req.getUserId(),CHANGE_TYPE_RECHARGE,req.getAmount(),balanceAfter);
        return getByUserId(req.getUserId());
    }

    /**
     * 扣款（balance >= amount AND version 乐观锁防超扣 + 同事务记流水）
     */
    @Transactional(rollbackFor = Exception.class)
    public Account deduct(AccountChangeRequest req) {
        Account account=getByUserId(req.getUserId());
        if(account.getBalance()<req.getAmount()){
            throw new BizException(400, "余额不足，当前余额(分)=" + account.getBalance());
        }
        int rows=accountMapper.deductWithVersion(
                req.getUserId(),req.getAmount(),account.getVersion()
        );
        if(rows==0){
            throw new BizException(409,"扣款失败（余额不足或并发冲突），请重试");
        }
        long balanceAfter=account.getBalance()-req.getAmount();
        saveLog(req.getOrderNo(),req.getUserId(),CHANGE_TYPE_DEDUCT,req.getAmount(),balanceAfter);
        return getByUserId(req.getUserId());
    }

    /**
     * 查询某用户的资金流水（最新的排最前）
     * @param userId
     * @return
     */
    public List<AccountLog> getLogsByUserId(Long userId) {
        return accountLogMapper.selectList(
                new LambdaQueryWrapper<AccountLog>()
                        .eq(AccountLog::getUserId, userId)
                        .orderByDesc(AccountLog::getId)
        );
    }


    /**
     * 写资金流水
     * @param orderNo
     * @param userId
     * @param changeType
     * @param amount
     * @param balanceAfter
     */
    private void saveLog(String orderNo, Long userId, int changeType, Long amount, Long balanceAfter) {
        AccountLog log = new AccountLog();
        log.setOrderNo(orderNo);
        log.setUserId(userId);
        log.setChangeType(changeType);
        log.setAmount(amount);
        log.setBalanceAfter(balanceAfter);
        log.setCreatedAt(LocalDateTime.now());
        accountLogMapper.insert(log);
    }

    /**
     * 原路退款（乐观锁退回余额 + 同事务记类型 3 退款流水）
     * @param req
     */
    @Transactional(rollbackFor = Exception.class)
    public Account refund(AccountChangeRequest req) {
        Account account=getByUserId(req.getUserId());
        int rows=accountMapper.rechargeWithVersion(
                req.getUserId(),req.getAmount(),account.getVersion()
        );
        if(rows==0){
            throw new BizException(409, "并发退款冲突，请重试");
        }
        long balanceAfter=account.getBalance()+req.getAmount();
        saveLog(req.getOrderNo(),req.getUserId(),CHANGE_TYPE_REFUND,req.getAmount(),balanceAfter);
        return getByUserId(req.getUserId());
    }
}
