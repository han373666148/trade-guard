package com.tradeguard.controller;

import com.tradeguard.common.Result;
import com.tradeguard.dto.AccountCreateRequest;
import com.tradeguard.entity.Account;
import com.tradeguard.service.AccountService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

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
}
