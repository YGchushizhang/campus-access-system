CREATE DATABASE IF NOT EXISTS campus_access DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE campus_access;

DROP TABLE IF EXISTS reconcile_pending;
DROP TABLE IF EXISTS anomaly_handle_log;
DROP TABLE IF EXISTS anomaly_record;
DROP TABLE IF EXISTS anomaly_rule;
DROP TABLE IF EXISTS watch_list;
DROP TABLE IF EXISTS query_plan;
DROP TABLE IF EXISTS export_task;
DROP TABLE IF EXISTS import_task;
DROP TABLE IF EXISTS reject_log;
DROP TABLE IF EXISTS pass_record_archive;
DROP TABLE IF EXISTS pass_record;
DROP TABLE IF EXISTS report_summary;
DROP TABLE IF EXISTS sys_operation_log_archive;
DROP TABLE IF EXISTS sys_login_log_archive;
DROP TABLE IF EXISTS sys_operation_log;
DROP TABLE IF EXISTS sys_login_log;
DROP TABLE IF EXISTS sys_param;
DROP TABLE IF EXISTS sys_dict_item;
DROP TABLE IF EXISTS sys_dict;
DROP TABLE IF EXISTS person;
DROP TABLE IF EXISTS access_device;
DROP TABLE IF EXISTS access_point;
DROP TABLE IF EXISTS building;
DROP TABLE IF EXISTS campus;
DROP TABLE IF EXISTS sys_department;
DROP TABLE IF EXISTS sys_user;
DROP TABLE IF EXISTS sys_role_permission;
DROP TABLE IF EXISTS sys_role;

CREATE TABLE sys_department (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  dept_code VARCHAR(32) NOT NULL,
  dept_name VARCHAR(64) NOT NULL,
  status TINYINT NOT NULL DEFAULT 1,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_dept_code (dept_code)
) ENGINE=InnoDB COMMENT='院系';

CREATE TABLE sys_role (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  role_code VARCHAR(32) NOT NULL,
  role_name VARCHAR(64) NOT NULL,
  description VARCHAR(255) NULL,
  builtin TINYINT NOT NULL DEFAULT 0,
  status TINYINT NOT NULL DEFAULT 1,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_role_code (role_code)
) ENGINE=InnoDB COMMENT='角色';

CREATE TABLE sys_role_permission (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  role_id BIGINT NOT NULL,
  perm_code VARCHAR(64) NOT NULL,
  UNIQUE KEY uk_role_perm (role_id, perm_code),
  KEY idx_perm (perm_code)
) ENGINE=InnoDB COMMENT='角色功能权限';

CREATE TABLE sys_user (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  username VARCHAR(32) NOT NULL,
  password VARCHAR(100) NOT NULL,
  real_name VARCHAR(32) NOT NULL,
  role_id BIGINT NOT NULL,
  dept_id BIGINT NULL,
  data_scope VARCHAR(16) NOT NULL DEFAULT 'ALL' COMMENT 'ALL=全校 DEPT=本院系',
  mask_enabled TINYINT NOT NULL DEFAULT 1 COMMENT '1=脱敏显示 0=明文',
  status TINYINT NOT NULL DEFAULT 1,
  fail_count INT NOT NULL DEFAULT 0,
  lock_until DATETIME NULL,
  last_login_time DATETIME NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_username (username),
  KEY idx_user_role (role_id)
) ENGINE=InnoDB COMMENT='系统用户';

CREATE TABLE campus (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  campus_code VARCHAR(32) NOT NULL,
  campus_name VARCHAR(64) NOT NULL,
  status TINYINT NOT NULL DEFAULT 1,
  sort INT NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_campus_code (campus_code)
) ENGINE=InnoDB COMMENT='校区';

CREATE TABLE building (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  building_code VARCHAR(32) NOT NULL,
  building_name VARCHAR(64) NOT NULL,
  campus_id BIGINT NOT NULL,
  status TINYINT NOT NULL DEFAULT 1,
  sort INT NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_building_code (building_code),
  KEY idx_building_campus (campus_id)
) ENGINE=InnoDB COMMENT='楼宇';

CREATE TABLE access_point (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  point_code VARCHAR(32) NOT NULL,
  point_name VARCHAR(64) NOT NULL,
  building_id BIGINT NOT NULL,
  point_type VARCHAR(16) NOT NULL COMMENT 'GATE/TEACHING/DORM/LAB',
  status TINYINT NOT NULL DEFAULT 1,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_point_code (point_code),
  KEY idx_point_building (building_id)
) ENGINE=InnoDB COMMENT='门禁点位';

CREATE TABLE access_device (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  device_code VARCHAR(32) NOT NULL,
  device_name VARCHAR(64) NOT NULL,
  model VARCHAR(64) NULL,
  point_id BIGINT NOT NULL,
  comm_type VARCHAR(16) NOT NULL DEFAULT 'WIRED' COMMENT 'WIRED/WIRELESS/OFFLINE',
  credential VARCHAR(64) NOT NULL,
  status TINYINT NOT NULL DEFAULT 1,
  last_report_time DATETIME NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_device_code (device_code),
  KEY idx_device_point (point_id)
) ENGINE=InnoDB COMMENT='门禁设备';

CREATE TABLE person (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  name VARCHAR(32) NOT NULL,
  person_type VARCHAR(16) NOT NULL COMMENT 'STUDENT/STAFF/VISITOR',
  student_no VARCHAR(32) NULL,
  staff_no VARCHAR(32) NULL,
  id_card VARCHAR(32) NULL,
  phone VARCHAR(20) NULL,
  card_no VARCHAR(32) NULL,
  dept_id BIGINT NULL,
  valid_from DATE NULL,
  valid_to DATE NULL,
  status TINYINT NOT NULL DEFAULT 1,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  KEY idx_person_card (card_no),
  KEY idx_person_student (student_no),
  KEY idx_person_staff (staff_no),
  KEY idx_person_idcard (id_card),
  KEY idx_person_dept (dept_id),
  KEY idx_person_name (name)
) ENGINE=InnoDB COMMENT='人员信息';

CREATE TABLE pass_record (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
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
  direction VARCHAR(8) NOT NULL COMMENT 'IN/OUT',
  pass_mode VARCHAR(16) NOT NULL COMMENT 'CARD/FACE/QRCODE/IDCARD',
  pass_result VARCHAR(16) NOT NULL COMMENT 'SUCCESS/FAIL',
  fail_reason VARCHAR(32) NULL COMMENT 'NO_PERMISSION/EXPIRED/VERIFY_FAILED/OTHER',
  snapshot_url VARCHAR(255) NULL,
  status VARCHAR(16) NOT NULL DEFAULT 'NORMAL' COMMENT 'NORMAL/PENDING_CLAIM/VOID',
  source VARCHAR(16) NOT NULL DEFAULT 'REALTIME' COMMENT 'REALTIME/IMPORT/REPLAY',
  handle_opinion VARCHAR(255) NULL,
  handle_user VARCHAR(64) NULL,
  handle_time DATETIME NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_event_id (event_id),
  KEY idx_time (pass_time),
  KEY idx_campus_time (campus_id, pass_time),
  KEY idx_building_time (building_id, pass_time),
  KEY idx_point_time (point_id, pass_time),
  KEY idx_person_time (person_id, pass_time),
  KEY idx_dept_time (dept_id, pass_time),
  KEY idx_direction_mode_time (direction, pass_mode, pass_time),
  KEY idx_result_point_time (pass_result, point_id, pass_time),
  KEY idx_status_time (status, pass_time),
  KEY idx_device_time (device_id, pass_time),
  KEY idx_source_time (source, pass_time)
) ENGINE=InnoDB COMMENT='通行记录';

CREATE TABLE pass_record_archive (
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
  KEY idx_archive_campus_time (campus_id, pass_time),
  KEY idx_archive_building_time (building_id, pass_time),
  KEY idx_archive_point_time (point_id, pass_time),
  KEY idx_archive_person_time (person_id, pass_time)
) ENGINE=InnoDB COMMENT='通行记录月归档';

CREATE TABLE reconcile_pending (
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

CREATE TABLE reject_log (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  device_code VARCHAR(64) NULL,
  event_id VARCHAR(64) NULL,
  reason VARCHAR(255) NOT NULL,
  raw_payload TEXT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  KEY idx_reject_time (created_at),
  KEY idx_reject_device (device_code, created_at)
) ENGINE=InnoDB COMMENT='上报拒收日志';

CREATE TABLE import_task (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  batch_id VARCHAR(64) NOT NULL,
  task_type VARCHAR(16) NOT NULL COMMENT 'RECORD/PERSON',
  file_name VARCHAR(255) NULL,
  total_count INT NOT NULL DEFAULT 0,
  valid_count INT NOT NULL DEFAULT 0,
  success_count INT NOT NULL DEFAULT 0,
  fail_count INT NOT NULL DEFAULT 0,
  status VARCHAR(16) NOT NULL DEFAULT 'PRECHECKED' COMMENT 'PRECHECKED/SUCCESS/FAILED',
  error_json MEDIUMTEXT NULL,
  operator_id BIGINT NULL,
  operator_name VARCHAR(32) NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  finished_at DATETIME NULL,
  UNIQUE KEY uk_batch_id (batch_id)
) ENGINE=InnoDB COMMENT='导入任务';

CREATE TABLE query_plan (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  name VARCHAR(64) NOT NULL,
  conditions TEXT NOT NULL,
  is_default TINYINT NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_user_plan (user_id, name)
) ENGINE=InnoDB COMMENT='常用查询方案';

CREATE TABLE export_task (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  user_name VARCHAR(64) NOT NULL,
  conditions TEXT NULL,
  condition_text VARCHAR(1000) NULL,
  row_count INT NOT NULL DEFAULT 0,
  mode VARCHAR(8) NOT NULL DEFAULT 'SYNC' COMMENT 'SYNC/ASYNC',
  status VARCHAR(16) NOT NULL DEFAULT 'RUNNING' COMMENT 'RUNNING/SUCCESS/FAILED',
  file_name VARCHAR(255) NULL,
  file_path VARCHAR(500) NULL,
  error_msg VARCHAR(500) NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  finished_at DATETIME NULL,
  KEY idx_export_time (created_at),
  KEY idx_export_user (user_id, created_at)
) ENGINE=InnoDB COMMENT='导出任务与审计';

CREATE TABLE anomaly_rule (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  rule_code VARCHAR(32) NOT NULL,
  rule_type VARCHAR(32) NOT NULL,
  rule_name VARCHAR(64) NOT NULL,
  point_ids VARCHAR(500) NULL COMMENT '适用点位ID，逗号分隔；空=全部点位',
  threshold_count INT NULL,
  threshold_minutes INT NULL,
  start_time VARCHAR(5) NULL COMMENT 'HH:mm',
  end_time VARCHAR(5) NULL COMMENT 'HH:mm',
  enabled TINYINT NOT NULL DEFAULT 1,
  priority INT NOT NULL DEFAULT 10,
  remark VARCHAR(255) NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_rule_code (rule_code),
  KEY idx_rule_type (rule_type)
) ENGINE=InnoDB COMMENT='异常通行规则';

CREATE TABLE anomaly_record (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  anomaly_no VARCHAR(32) NOT NULL,
  rule_id BIGINT NOT NULL,
  rule_type VARCHAR(32) NOT NULL,
  record_id BIGINT NOT NULL,
  event_id VARCHAR(64) NULL,
  person_id BIGINT NULL,
  person_name VARCHAR(32) NULL,
  dept_id BIGINT NULL,
  point_id BIGINT NULL,
  point_name VARCHAR(64) NULL,
  occur_time DATETIME NOT NULL,
  level VARCHAR(8) NOT NULL DEFAULT 'MEDIUM',
  status VARCHAR(16) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/HANDLED',
  handle_type VARCHAR(20) NULL,
  handle_opinion VARCHAR(500) NULL,
  handle_user_id BIGINT NULL,
  handle_user_name VARCHAR(32) NULL,
  handle_time DATETIME NULL,
  change_reason VARCHAR(500) NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_record_rule (record_id, rule_id),
  UNIQUE KEY uk_anomaly_no (anomaly_no),
  KEY idx_anomaly_status_time (status, occur_time),
  KEY idx_anomaly_type_time (rule_type, occur_time)
) ENGINE=InnoDB COMMENT='异常记录';

CREATE TABLE anomaly_handle_log (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  anomaly_id BIGINT NOT NULL,
  action VARCHAR(32) NOT NULL,
  handle_type VARCHAR(20) NULL,
  opinion VARCHAR(500) NULL,
  change_reason VARCHAR(500) NULL,
  operator_id BIGINT NULL,
  operator_name VARCHAR(32) NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  KEY idx_ah_anomaly (anomaly_id)
) ENGINE=InnoDB COMMENT='异常处置留痕';

CREATE TABLE watch_list (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  person_id BIGINT NOT NULL,
  person_name VARCHAR(32) NULL,
  person_no VARCHAR(32) NULL,
  dept_id BIGINT NULL,
  reason VARCHAR(255) NOT NULL,
  valid_from DATETIME NOT NULL,
  valid_to DATETIME NULL,
  status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE/EXPIRED/REVOKED',
  remark VARCHAR(255) NULL,
  created_by VARCHAR(32) NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  KEY idx_watch_person (person_id, status),
  KEY idx_watch_valid (status, valid_from, valid_to)
) ENGINE=InnoDB COMMENT='关注名单';

CREATE TABLE report_summary (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  report_date DATE NOT NULL,
  report_type VARCHAR(16) NOT NULL DEFAULT 'DAILY',
  file_name VARCHAR(255) NULL,
  file_path VARCHAR(500) NULL,
  summary_json TEXT NULL,
  version INT NOT NULL DEFAULT 1,
  triggered_by VARCHAR(16) NOT NULL DEFAULT 'AUTO',
  status VARCHAR(16) NOT NULL DEFAULT 'SUCCESS' COMMENT 'SUCCESS/FAILED',
  error_msg VARCHAR(500) NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_report_date (report_date, report_type)
) ENGINE=InnoDB COMMENT='统计报表/每日汇总';

CREATE TABLE sys_login_log (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  username VARCHAR(64) NULL,
  real_name VARCHAR(32) NULL,
  success TINYINT NOT NULL DEFAULT 1,
  ip VARCHAR(64) NULL,
  message VARCHAR(255) NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  KEY idx_login_time (created_at),
  KEY idx_login_user (username, created_at)
) ENGINE=InnoDB COMMENT='登录日志';

CREATE TABLE sys_login_log_archive (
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

CREATE TABLE sys_operation_log (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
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
  KEY idx_oplog_time (created_at),
  KEY idx_oplog_type (log_type, created_at),
  KEY idx_oplog_user (username, created_at)
) ENGINE=InnoDB COMMENT='操作日志';

CREATE TABLE sys_operation_log_archive (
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

CREATE TABLE sys_dict (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  dict_code VARCHAR(32) NOT NULL,
  dict_name VARCHAR(64) NOT NULL,
  remark VARCHAR(255) NULL,
  UNIQUE KEY uk_dict_code (dict_code)
) ENGINE=InnoDB COMMENT='数据字典类别';

CREATE TABLE sys_dict_item (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  dict_code VARCHAR(32) NOT NULL,
  item_code VARCHAR(32) NOT NULL,
  item_name VARCHAR(64) NOT NULL,
  sort INT NOT NULL DEFAULT 0,
  status TINYINT NOT NULL DEFAULT 1,
  remark VARCHAR(255) NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_dict_item (dict_code, item_code)
) ENGINE=InnoDB COMMENT='数据字典项';

CREATE TABLE sys_param (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  param_key VARCHAR(64) NOT NULL,
  param_name VARCHAR(64) NOT NULL,
  param_value VARCHAR(255) NOT NULL,
  value_type VARCHAR(16) NOT NULL DEFAULT 'NUMBER',
  remark VARCHAR(255) NULL,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_param_key (param_key)
) ENGINE=InnoDB COMMENT='查询参数';
-- 归档实现见 docs/04-05设计补充_归档_索引_分页.md：由 ArchiveTask（每月 1 日 01:30）按批迁移，
-- 不使用数据库 EVENT 调度，避免与应用层定时任务重复归档。