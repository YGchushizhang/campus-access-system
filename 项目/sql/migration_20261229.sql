USE campus_access;

CREATE TABLE IF NOT EXISTS pass_record_archive (
  id BIGINT PRIMARY KEY,
  event_id VARCHAR(64) NOT NULL,
  device_id BIGINT NULL,
  device_code VARCHAR(32) NOT NULL,
  point_id BIGINT NOT NULL,
  building_id BIGINT NOT NULL,
  campus_id BIGINT NOT NULL,
  dept_id BIGINT NULL,
  person_id BIGINT NULL,
  person_key VARCHAR(64) NULL,
  person_name VARCHAR(32) NULL,
  pass_time DATETIME NOT NULL,
  direction VARCHAR(8) NOT NULL,
  pass_mode VARCHAR(16) NOT NULL,
  pass_result VARCHAR(16) NOT NULL,
  fail_reason VARCHAR(32) NULL,
  snapshot_url VARCHAR(255) NULL,
  status VARCHAR(16) NOT NULL DEFAULT 'NORMAL',
  source VARCHAR(16) NOT NULL DEFAULT 'REALTIME',
  handle_opinion VARCHAR(255) NULL,
  handle_user VARCHAR(64) NULL,
  handle_time DATETIME NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  archived_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_archive_event_id (event_id),
  KEY idx_archive_time (pass_time),
  KEY idx_archive_point_time (point_id, pass_time),
  KEY idx_archive_person_time (person_id, pass_time)
) ENGINE=InnoDB COMMENT='通行记录月归档';

CREATE TABLE IF NOT EXISTS reconcile_pending (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  device_id BIGINT NOT NULL,
  device_code VARCHAR(32) NOT NULL,
  start_time DATETIME NOT NULL,
  end_time DATETIME NOT NULL,
  gap_minutes INT NOT NULL,
  status VARCHAR(16) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/RESOLVED',
  notified TINYINT NOT NULL DEFAULT 0,
  notify_time DATETIME NULL,
  notify_target VARCHAR(64) NULL,
  remark VARCHAR(500) NULL,
  handled_at DATETIME NULL,
  handled_by VARCHAR(64) NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_reconcile_gap (device_id, start_time, end_time),
  KEY idx_reconcile_status (status, start_time),
  KEY idx_reconcile_device (device_id, start_time)
) ENGINE=InnoDB COMMENT='对账缺失待处理';

CREATE TABLE IF NOT EXISTS sys_login_log_archive (
  id BIGINT PRIMARY KEY,
  username VARCHAR(64) NULL,
  real_name VARCHAR(32) NULL,
  success TINYINT NOT NULL DEFAULT 1,
  ip VARCHAR(64) NULL,
  message VARCHAR(255) NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  archived_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  KEY idx_login_archive_time (created_at)
) ENGINE=InnoDB COMMENT='登录日志归档';

CREATE TABLE IF NOT EXISTS sys_operation_log_archive (
  id BIGINT PRIMARY KEY,
  user_id BIGINT NULL,
  username VARCHAR(64) NULL,
  real_name VARCHAR(32) NULL,
  log_type VARCHAR(32) NOT NULL,
  module VARCHAR(32) NULL,
  content VARCHAR(500) NULL,
  method VARCHAR(10) NULL,
  url VARCHAR(255) NULL,
  ip VARCHAR(64) NULL,
  result VARCHAR(16) NOT NULL DEFAULT 'SUCCESS',
  cost_ms INT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  archived_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  KEY idx_oplog_archive_time (created_at),
  KEY idx_oplog_archive_type (log_type, created_at)
) ENGINE=InnoDB COMMENT='操作日志归档';

INSERT IGNORE INTO sys_param (param_key, param_name, param_value, value_type, remark)
VALUES ('archive_retention_months','通行记录在线保留月数','12','NUMBER','超过该月数的通行记录按月归档，在线可查询最近12个月');
