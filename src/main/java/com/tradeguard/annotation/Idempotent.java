package com.tradeguard.annotation;

import java.lang.annotation.*;

@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface Idempotent {

    /** 业务前缀，用于隔离不同接口的防重 Key（如 trade:pay、trade:refund） */
    String prefix() default "default";

    /** 动态提取业务 Key 的 SpEL 表达式（如 "#orderNo"、"#req.orderNo"） */
    String key();

    /** 防重窗口过期时间（单位：秒），默认 10 秒 */
    long expireSeconds() default 10L;

    /** 业务执行抛异常时是否自动删除 Key（默认 true：比如余额不足失败后，允许用户充值完立刻重试） */
    boolean deleteOnException() default true;

    /** 触发防重拦截时的提示文案 */
    String message() default "请勿重复提交";
}