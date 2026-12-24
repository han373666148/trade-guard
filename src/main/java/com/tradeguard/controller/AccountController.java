package com.tradeguard.controller;

import com.tradeguard.annotation.Idempotent;
import com.tradeguard.common.Result;
import com.tradeguard.dto.AccountChangeRequest;
import com.tradeguard.dto.AccountCreateRequest;
import com.tradeguard.entity.Account;
import com.tradeguard.entity.AccountLog;
import com.tradeguard.service.AccountService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/account")
@RequiredArgsConstructor
public class AccountController {

    private final AccountService accountService;

    /**
     * 开户
     * @param req
     * @return
     */
    @PostMapping("/create")
    public Result<Account> createAccount(@Valid @RequestBody AccountCreateRequest req){
        return Result.ok(accountService.createAccount(req));
    }

    /**
     * 查询余额
     * @param userId
     * @return
     */
    @GetMapping("/{userId}")
    public Result<Account> getBalance(@PathVariable Long userId){
        return Result.ok(accountService.getByUserId(userId));
    }

    /**
     * 充值
     * @param req
     * @return
     */
    @Idempotent(prefix = "account:recharge", key = "#req.orderNo", expireSeconds = 10, message = "充值请求处理中，请勿重复提交")
    @PostMapping("/recharge")
    public Result<Account> recharge(@Valid @RequestBody AccountChangeRequest req){
        return Result.ok(accountService.recharge(req));
    }

    /**
     * 扣款
     * @param req
     * @return
     */
    @Idempotent(prefix = "account:deduct", key = "#req.orderNo", expireSeconds = 10, message = "扣款请求处理中，请勿重复提交")
    @PostMapping("/deduct")
    public Result<Account> deduct(@Valid @RequestBody AccountChangeRequest req){
        return Result.ok(accountService.deduct(req));
    }

    /**
     * 查询某用户的资金流水
     * @param userId
     * @return
     */
    @GetMapping("/{userId}/logs")
    public Result<List<AccountLog>> getLogs(@PathVariable Long userId){
        return Result.ok(accountService.getLogsByUserId(userId));
    }
}
