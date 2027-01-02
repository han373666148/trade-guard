# Trade-Guard

面向开放平台 API 计费场景的**预充值账户交易与准实时对账服务**。围绕“资金零超扣、重复请求零重扣、跨系统事件最终一致、异常账务准实时兜底”四个核心问题进行工程设计与并发压测验证。

## 技术栈

| 分类 | 选型 |
| :--- | :--- |
| 基础框架 | Java 17、Spring Boot 3.4.5、Spring AOP、Spring Scheduling |
| 数据存储 | MySQL 8.0（InnoDB）、MyBatis-Plus 3.5.7 |
| 缓存与防重 | Redis（StringRedisTemplate + Lua 原子脚本） |
| 消息队列 | RabbitMQ 4.4.2（Direct Exchange、持久化队列、手动 ACK） |
| 测试与压测 | JUnit 5、`CountDownLatch` 并发测试、Apache JMeter 5.6.3 |

---

## 核心架构与数据流

```mermaid
flowchart LR
    Client["客户端 / 开放平台调用方"] --> AOP["@Idempotent 防重切面<br/>Redis + Lua 原子抢占<br/>异常降级放行"]
    AOP --> Trade["TradeService.payOrder<br/>READ_COMMITTED 事务"]

    subgraph LocalTx["本地 MySQL 事务（原子提交 / 回滚）"]
        Trade --> Order["t_trade_order<br/>状态机 CAS: INIT -> PAID"]
        Trade --> Account["t_account<br/>version 乐观锁 + 3次随机退避自旋"]
        Account --> Log["t_account_log<br/>唯一索引 uk_order_type 防重记流水"]
        Trade --> Msg["t_local_message<br/>同库落盘 status=0"]
    end

    Trade -- "TransactionSynchronization.afterCommit" --> Pub["TradeEventPublisher<br/>自定义 mqSendExecutor 线程池"]
    Pub --> MQ["RabbitMQ<br/>trade.event.exchange -> trade.paid.queue"]
    Retry["LocalMessageRetryJob<br/>CAS 抢占 + 指数退避补发"] --> Msg
    Retry --> MQ

    MQ --> Consumer["TradePaidConsumer<br/>Redis SET NX 按 msgId 幂等 + 手动 ACK"]

    Reconcile["ReconcileJob / ReconcileService<br/>id 游标分批 + 5分钟安全窗口"] -. 双向核对 .-> Order
    Reconcile -. 双向核对 .-> Log
    Reconcile --> Diff["t_reconcile_diff<br/>uk_date_order_type + INSERT IGNORE"]
```

---

## 核心工程设计

### 1. 三级幂等防线 + Redis 故障降级
* **前置防重切面**（`IdempotentAspect`）：声明 `@Order(Ordered.HIGHEST_PRECEDENCE)` 保证锁位于 `@Transactional` 外层；通过 `idempotent_acquire.lua` 原子 `SET NX EX` 写入随机 `requestToken`，异常时通过 `idempotent_release.lua` 比对 `token` 释放，避免误删其他请求锁。
* **高可用降级**：捕获 `DataAccessException | RedisException` 后记录告警并降级放行，避免 Redis 抖动阻断支付主链路。
* **数据库兜底**：订单表通过状态机 CAS（`WHERE order_no = ? AND status = 0`）拦截重入，资金流水表通过联合唯一索引 `uk_order_type(order_no, change_type)` 杜绝重复记账。

### 2. 热点账户乐观锁有限自旋 + `READ_COMMITTED`
* 扣款（`AccountService.deduct`）基于 `WHERE user_id = ? AND version = ? AND balance >= ?` 实现乐观锁防超扣，保障每笔流水 `balance_after` 快照严格连续准确。
* 事务隔离级别显式配置为 `Isolation.READ_COMMITTED`，避免 InnoDB 默认 `REPEATABLE READ` 复用首次快照 `ReadView` 导致自旋重试读到旧 `version` 的问题。
* 冲突时执行最多 **3 次有限自旋 + 10~30ms 随机退避**，在打散热点竞争的同时控制数据库连接占用。

### 3. 本地消息表最终一致性
* 支付成功事务内同库写入 `t_local_message`，注册 `TransactionSynchronization.afterCommit()` 回调，在事务真正提交后由有界线程池 `mqSendExecutor`（core 2 / max 4 / queue 200 / `CallerRunsPolicy`）异步投递至 RabbitMQ，避免回滚产生“幽灵消息”。
* **消费端幂等**：`TradePaidConsumer` 按 `msgId` 执行 Redis `SET NX`（24h TTL）防重消费，配合 `acknowledge-mode: manual` 手动 `basicAck` / `basicNack`。
* **定时补偿与死信**：`LocalMessageRetryJob` 定期扫描到期消息，先通过数据库 CAS（`status IN (0, 2) -> 4`）抢占执行权，失败按 `10s → 30s → 2m → 10m` 指数退避重试，达到 5 次置为 `DEAD(3)` 触发人工介入告警。

### 4. 准实时游标对账 + T+1 兜底
* **防 OOM 与深分页**：`ReconcileService` 按主键游标 `WHERE id > #{lastId} ORDER BY id ASC LIMIT 500` 分批双向核对订单表（`status IN (1, 3)`）与扣款流水表（`change_type = 2`），精准检出 `1-单边订单`、`2-单边流水`、`3-金额不一致` 三类异常。
* **防在途假差异**：仅核对 `now - 5 分钟` 之前的稳态交易；同时配置每 10 分钟当日准实时任务 + 次日 `00:10` T+1 全天复核任务，覆盖跨天最后 5 分钟窗口。
* **幂等入库与 CAS 核销**：差异表建立联合唯一索引 `uk_date_order_type(reconcile_date, order_no, diff_type)` 配合 `INSERT IGNORE` 支持任意重跑；运维核销通过 `WHERE id = ? AND status = 0` CAS 防重复操作。

---

## JMeter 高并发压测报告

> 测试环境：本机 Windows 11 + Java 17 + MySQL 8.0 + Redis + RabbitMQ 4.4.2，JMeter 5.6.3（响应断言校验 JSON 业务码 `"code":200`）。压测脚本归档于 `docs/jmeter/`。

### 场景一：同订单 200 并发重复支付（防重幂等验证）
使用 `Synchronizing Timer` 让 200 个线程同一毫秒齐发 `POST /trade/pay/{orderNo}`：

| 并发模型 | 样本数 | 业务成功（200） | 幂等拦截（409） | 吞吐量 | 平均耗时 / P95 | 数据库核对 |
| :--- | :---: | :---: | :---: | :---: | :---: | :--- |
| 200 线程集合点齐发 | 200 | **1（0.50%）** | **199（99.50%）** | **766.3/s** | 137ms / 230ms | 余额只扣 1 次、流水 1 条、**0 重扣** |

![同订单200并发重复支付聚合报告](docs/jmeter/01-pay-idempotent-200.png)

### 场景二：热点账户 20 线程 × 25 循环并发扣款（无重试 vs 3 次自旋对比）
对同一热点账户并发发起 500 笔不同订单号的 `POST /account/deduct`：

| 策略 | 成功率 | 冲突失败率（409） | 原始吞吐量 | 有效扣款 TPS | 平均耗时 | P99 耗时 | 账务一致性 |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: | :--- |
| 无重试（`MAX_DEDUCT_RETRY = 1`） | 11.60%（58/500） | 88.40% | 154.9/s | ~18.0/s | 108ms | 1651ms | 0 超扣 |
| **3 次有限自旋 + 随机退避（`MAX_DEDUCT_RETRY = 3`）** | **100.00%（500/500）** | **0.00%** | 34.8/s | **34.8/s（+93%）** | 530ms | **633ms** | 0 超扣、快照严格连续 |

> 说明：无重试组 `154.9/s` 的高原始吞吐量中，88.4% 为乐观锁冲突后直接返回 `409` 的失败请求，实际有效扣款 TPS 仅约 `18.0/s`。引入 3 次随机退避自旋后，成功率由 `11.6%` 提升至 `100%`，有效扣款 TPS 接近翻倍，且 P99 长尾延迟由 `1651ms` 降至 `633ms`。

| 无重试（`MAX_DEDUCT_RETRY = 1`） | 3 次自旋 + 随机退避（`MAX_DEDUCT_RETRY = 3`） |
| :---: | :---: |
| ![无重试聚合报告](docs/jmeter/02-hotspot-noretry.png) | ![3次自旋聚合报告](docs/jmeter/02-hotspot-retry3.png) |

---

## 核心 API 一览

| 模块 | 方法与路径 | 说明 |
| :--- | :--- | :--- |
| 账户 | `POST /account/create` | 账户开户 |
| 账户 | `GET /account/{userId}` | 查询账户余额与版本号 |
| 账户 | `POST /account/recharge` | 账户充值（`@Idempotent` + 乐观锁 + 流水） |
| 账户 | `POST /account/deduct` | 账户扣款（`@Idempotent` + 3 次自旋乐观锁 + 流水） |
| 账户 | `GET /account/{userId}/logs` | 查询账户资金流水 |
| 交易 | `POST /trade/create` | 创建待支付订单 |
| 交易 | `POST /trade/pay/{orderNo}` | 支付订单（状态机 CAS + 扣款 + 本地消息表 + 异步 MQ） |
| 交易 | `POST /trade/close/{orderNo}` | 关闭未支付订单 |
| 交易 | `POST /trade/refund/{orderNo}` | 原路退款（状态机 CAS + 退余额 + 退款流水） |
| 交易 | `GET /trade/{orderNo}/messages` | 查询订单关联本地消息 |
| 对账 | `POST /reconcile/run?date=yyyy-MM-dd` | 手动触发指定日期对账（默认当日） |
| 对账 | `GET /reconcile/diffs?date=&status=` | 按日期与状态查询对账差异 |
| 对账 | `POST /reconcile/diffs/{id}/fix` | CAS 核销修复单条差异记录 |

---

## 本地快速启动

1. **初始化数据库**：在 MySQL 8.0 中执行 [trade-guard.sql](trade-guard.sql) 创建 `trade_guard` 库与 5 张核心表。
2. **配置中间件与本地密钥**：确保本地 MySQL（`3306`）、Redis（`6379`）、RabbitMQ（`5672`）正常运行；通过环境变量（`MYSQL_PASSWORD` / `REDIS_PASSWORD` / `RABBITMQ_PASSWORD`）或在 `src/main/resources/application-local.yaml`（已被 `.gitignore` 忽略）中配置本地连接密码。
3. **启动应用**：
   ```bash
   ./mvnw spring-boot:run
   ```
4. **运行全量自动化测试**（涵盖并发支付/退款/热点扣款、MQ 消费幂等、三类对账差异与核销）：
   ```bash
   ./mvnw test
   ```
