package com.tradeguard.controller;

import com.tradeguard.annotation.Idempotent;
import com.tradeguard.common.BizException;
import com.tradeguard.common.Result;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/test/idempotent")
public class IdempotentTestController {

    /**
     * 用例 A：正常放行与 10 秒防重拦截
     */
    @Idempotent(prefix = "demo", key = "#bizKey", expireSeconds = 10, message = "10秒内请勿重复提交")
    @PostMapping("/{bizKey}")
    public Result<String> testSuccess(@PathVariable String bizKey) {
        return Result.ok("请求放行成功，bizKey=" + bizKey);
    }

    /**
     * 用例 B：模拟业务异常，验证 Lua 自动释放 Key（不锁死重试）
     */
    @Idempotent(prefix = "demo:fail", key = "#bizKey", expireSeconds = 10)
    @PostMapping("/fail/{bizKey}")
    public Result<String> testFail(@PathVariable String bizKey) {
        throw new BizException(400, "模拟业务失败（如余额不足）");
    }
}