package com.tradeguard;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@MapperScan("com.tradeguard.mapper")
public class TradeGuardApplication {
    public static void main(String[] args) {
        SpringApplication.run(TradeGuardApplication.class, args);
    }
}
