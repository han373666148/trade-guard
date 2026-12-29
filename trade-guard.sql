CREATE DATABASE IF NOT EXISTS trade_guard DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE trade_guard;

-- 1. 账户表（乐观锁防超扣核心表）
CREATE TABLE t_account (
                           id BIGINT PRIMARY KEY AUTO_INCREMENT,
                           user_id BIGINT NOT NULL COMMENT '用户ID',
                           balance BIGINT NOT NULL DEFAULT 0 COMMENT '可用余额(单位:分)',
                           version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
                           created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
                           updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
                           UNIQUE KEY uk_user_id (user_id)
) ENGINE=InnoDB COMMENT='资金账户表';

-- 2. 资金流水表（每动一次余额必记一笔，用于对账）
CREATE TABLE t_account_log (
                               id BIGINT PRIMARY KEY AUTO_INCREMENT,
                               order_no VARCHAR(64) NOT NULL COMMENT '业务单号',
                               user_id BIGINT NOT NULL COMMENT '用户ID',
                               change_type TINYINT NOT NULL COMMENT '1-充值 2-扣款 3-退款',
                               amount BIGINT NOT NULL COMMENT '变动金额(单位:分)',
                               balance_after BIGINT NOT NULL COMMENT '变动后余额(单位:分)',
                               created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
                               UNIQUE KEY uk_order_type (order_no, change_type),
                               KEY idx_user_id (user_id)
) ENGINE=InnoDB COMMENT='账户资金流水表';

-- 3. 交易订单表（状态机管控核心表）
CREATE TABLE t_trade_order (
                               id BIGINT PRIMARY KEY AUTO_INCREMENT,
                               order_no VARCHAR(64) NOT NULL COMMENT '全局唯一订单号',
                               user_id BIGINT NOT NULL COMMENT '用户ID',
                               amount BIGINT NOT NULL COMMENT '订单金额(单位:分)',
                               status TINYINT NOT NULL DEFAULT 0 COMMENT '0-INIT待支付 1-PAID已支付 2-CLOSED已关闭 3-REFUNDED已退款',
                               created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
                               updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
                               UNIQUE KEY uk_order_no (order_no),
                               KEY idx_user_id (user_id)
) ENGINE=InnoDB COMMENT='交易订单表';

-- 4. 本地消息表（后续实现最终一致性用）
CREATE TABLE t_local_message (
                                 id BIGINT PRIMARY KEY AUTO_INCREMENT,
                                 msg_id VARCHAR(64) NOT NULL COMMENT '消息唯一ID',
                                 biz_key VARCHAR(64) NOT NULL COMMENT '关联订单号',
                                 payload TEXT NOT NULL COMMENT '消息体JSON',
                                 status TINYINT NOT NULL DEFAULT 0 COMMENT '0-待发送 1-已发送 2-发送失败',
                                 retry_count INT NOT NULL DEFAULT 0 COMMENT '重试次数',
                                 next_retry_time DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '下次重试时间',
                                 created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
                                 updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
                                 UNIQUE KEY uk_msg_id (msg_id),
                                 KEY idx_status_retry (status, next_retry_time)
) ENGINE=InnoDB COMMENT='本地消息表';

-- 5. 对账差异表（后续 T+1 / 准实时对账用）
CREATE TABLE t_reconcile_diff (
                                  id BIGINT PRIMARY KEY AUTO_INCREMENT,
                                  reconcile_date DATE NOT NULL COMMENT '对账日期',
                                  order_no VARCHAR(64) NOT NULL COMMENT '异常订单号',
                                  diff_type TINYINT NOT NULL COMMENT '1-单边订单 2-单边流水 3-金额不一致',
                                  order_amount BIGINT DEFAULT 0 COMMENT '订单金额(分)',
                                  log_amount BIGINT DEFAULT 0 COMMENT '流水金额(分)',
                                  status TINYINT NOT NULL DEFAULT 0 COMMENT '0-待处理 1-已修复',
                                  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
                                  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
                                  KEY idx_date_status (reconcile_date, status),UNIQUE KEY uk_date_order_type (reconcile_date, order_no, diff_type)
) ENGINE=InnoDB COMMENT='对账差异记录表';