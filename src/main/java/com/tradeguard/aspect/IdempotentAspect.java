package com.tradeguard.aspect;

import com.tradeguard.annotation.Idempotent;
import com.tradeguard.common.BizException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.lang.reflect.Method;
import java.util.Collections;
import java.util.UUID;

@Slf4j
@Aspect
@Component
@Order(Ordered.HIGHEST_PRECEDENCE) // 确保防重切面永远在 @Transactional 外层执行
@RequiredArgsConstructor
public class IdempotentAspect {

    private static final ExpressionParser SPEL_PARSER = new SpelExpressionParser();
    private static final DefaultParameterNameDiscoverer NAME_DISCOVERER = new DefaultParameterNameDiscoverer();

    private static final DefaultRedisScript<Long> ACQUIRE_SCRIPT;
    private static final DefaultRedisScript<Long> RELEASE_SCRIPT;

    static {
        ACQUIRE_SCRIPT = new DefaultRedisScript<>();
        ACQUIRE_SCRIPT.setLocation(new ClassPathResource("lua/idempotent_acquire.lua"));
        ACQUIRE_SCRIPT.setResultType(Long.class);

        RELEASE_SCRIPT = new DefaultRedisScript<>();
        RELEASE_SCRIPT.setLocation(new ClassPathResource("lua/idempotent_release.lua"));
        RELEASE_SCRIPT.setResultType(Long.class);
    }

    private final StringRedisTemplate stringRedisTemplate;

    /**
     * 环绕通知：拦截所有贴了 @Idempotent 注解的方法
     */
    @Around("@annotation(com.tradeguard.annotation.Idempotent)")
    public Object around(ProceedingJoinPoint joinPoint) throws Throwable {
        // 直接从被拦截的方法上取出 @Idempotent 注解（彻底避开 AOP 参数绑定坑）
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        Idempotent idempotent = signature.getMethod().getAnnotation(Idempotent.class);
        // 1. 解析 SpEL 表达式，动态提取本次请求的防重业务 Key（如订单号）
        String bizKey = parseKey(joinPoint, idempotent.key());
        if (!StringUtils.hasText(bizKey)) {
            throw new BizException(400, "防重 Key 不能为空");
        }
        String redisKey = "idempotent:" + idempotent.prefix() + ":" + bizKey;

        // 2. 生成当前请求专属 Token，并执行 Lua 脚本原子抢占 Key
        //    注意：StringRedisTemplate 传参必须是 String，所以过期时间要转成 String.valueOf(...)
        String requestToken = UUID.randomUUID().toString();
        Long acquired = stringRedisTemplate.execute(
                ACQUIRE_SCRIPT,
                Collections.singletonList(redisKey),
                requestToken,
                String.valueOf(idempotent.expireSeconds())
        );

        // 3. 返回值不是 1，说明 Key 已存在 -> 直接拦截，不执行目标业务方法！
        if (!Long.valueOf(1L).equals(acquired)) {
            log.warn("触发防重拦截，redisKey={}", redisKey);
            throw new BizException(409, idempotent.message());
        }

        // 4. 放行执行真实业务逻辑
        try {
            return joinPoint.proceed();
        } catch (Throwable ex) {
            // 5. 如果业务执行失败（如余额不足）且配置了异常释放，用 Lua 安全删掉 Key，方便用户立刻重试
            if (idempotent.deleteOnException()) {
                stringRedisTemplate.execute(
                        RELEASE_SCRIPT,
                        Collections.singletonList(redisKey),
                        requestToken
                );
                log.info("业务异常已安全释放防重 Key，redisKey={}", redisKey);
            }
            throw ex;
        }
    }

    /**
     * 用 SpEL 把 "#orderNo"、"#req.orderNo" 这类表达式解析成真实入参值
     */
    private String parseKey(ProceedingJoinPoint joinPoint, String spel) {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        Method method = signature.getMethod();
        String[] paramNames = NAME_DISCOVERER.getParameterNames(method);
        Object[] args = joinPoint.getArgs();

        StandardEvaluationContext context = new StandardEvaluationContext();
        if (args != null) {
            for (int i = 0; i < args.length; i++) {
                context.setVariable("p" + i, args[i]);
                context.setVariable("a" + i, args[i]);
                if (paramNames != null && i < paramNames.length) {
                    context.setVariable(paramNames[i], args[i]);
                }
            }
        }
        Object value = SPEL_PARSER.parseExpression(spel).getValue(context);
        return value == null ? null : value.toString();
    }
}