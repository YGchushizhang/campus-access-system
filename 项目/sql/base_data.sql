USE campus_access;
-- -------------------------------------------------------------
-- 幂等清理：可重复执行（与 schema.sql 配套，作为测试准入环境就绪脚本）
-- 按业务依赖逆序清理，避免重复执行导致主键冲突与脏数据残留
-- -------------------------------------------------------------
DELETE FROM anomaly_handle_log;
DELETE FROM anomaly_record;
DELETE FROM watch_list;
DELETE FROM query_plan;
DELETE FROM export_task;
DELETE FROM import_task;
DELETE FROM reject_log;
DELETE FROM pass_record;
DELETE FROM report_summary;
DELETE FROM sys_operation_log;
DELETE FROM sys_login_log;
DELETE FROM anomaly_rule;
DELETE FROM sys_param;
DELETE FROM sys_dict_item;
DELETE FROM sys_dict;
DELETE FROM person;
DELETE FROM access_device;
DELETE FROM access_point;
DELETE FROM building;
DELETE FROM campus;
DELETE FROM sys_role_permission;
DELETE FROM sys_user;
DELETE FROM sys_role;
DELETE FROM sys_department;

-- 院系
INSERT INTO sys_department (id, dept_code, dept_name, status) VALUES
(1,'CS','计算机学院',1),(2,'EE','电子信息学院',1),(3,'ME','机械工程学院',1),
(4,'EM','经济管理学院',1),(5,'FL','外国语学院',1),(6,'PE','体育学院',1);

-- 角色
INSERT INTO sys_role (id, role_code, role_name, description, builtin) VALUES
(1,'ADMIN','系统管理员','维护账号、角色权限、数据范围、基础信息与日志',1),
(2,'SECURITY','保卫处门禁管理员','查询全校通行记录、还原轨迹、处置异常、查看导出统计报表',1),
(3,'COUNSELOR','院系辅导员','在本院系数据范围内查询学生通行记录与轨迹、查看本院系统计',1),
(4,'AUDITOR','学校管理层/审计查看','只读查看统计概览与图表，不查看人员明细与抓拍图片',1);

-- 角色功能权限
INSERT INTO sys_role_permission (role_id, perm_code)
SELECT 1, p FROM (
  SELECT 'dashboard:view' p UNION ALL SELECT 'record:view' UNION ALL SELECT 'record:export' UNION ALL SELECT 'record:plan'
  UNION ALL SELECT 'trace:view' UNION ALL SELECT 'ingest:view' UNION ALL SELECT 'ingest:edit'
  UNION ALL SELECT 'anomaly:view' UNION ALL SELECT 'anomaly:handle' UNION ALL SELECT 'anomaly:rule' UNION ALL SELECT 'anomaly:watch'
  UNION ALL SELECT 'stats:view' UNION ALL SELECT 'stats:export'
  UNION ALL SELECT 'base:point' UNION ALL SELECT 'base:point:edit'
  UNION ALL SELECT 'base:device' UNION ALL SELECT 'base:device:edit'
  UNION ALL SELECT 'base:person' UNION ALL SELECT 'base:person:edit' UNION ALL SELECT 'base:person:import' UNION ALL SELECT 'base:person:export'
  UNION ALL SELECT 'base:dict' UNION ALL SELECT 'base:dict:edit'
  UNION ALL SELECT 'export:audit'
  UNION ALL SELECT 'system:user' UNION ALL SELECT 'system:user:edit'
  UNION ALL SELECT 'system:role' UNION ALL SELECT 'system:role:edit'
  UNION ALL SELECT 'system:log' UNION ALL SELECT 'system:log:export'
) t;

INSERT INTO sys_role_permission (role_id, perm_code) VALUES
(2,'dashboard:view'),(2,'record:view'),(2,'record:export'),(2,'record:plan'),(2,'trace:view'),
(2,'ingest:view'),(2,'ingest:edit'),(2,'anomaly:view'),(2,'anomaly:handle'),(2,'anomaly:rule'),
(2,'anomaly:watch'),(2,'stats:view'),(2,'stats:export'),
(3,'dashboard:view'),(3,'record:view'),(3,'record:export'),(3,'record:plan'),(3,'trace:view'),(3,'stats:view'),
(4,'dashboard:view'),(4,'stats:view');

-- 演示账号（口令均为 BCrypt 哈希）
INSERT INTO sys_user (id, username, password, real_name, role_id, dept_id, data_scope, mask_enabled, status) VALUES
(1,'admin','$2a$10$CaFRAO.qgN0hCcLv2WM5Levx302J53I1u06bSPnqQ5TFjB4Gbeuam','系统管理员',1,NULL,'ALL',1,1),
(2,'security','$2a$10$JD6t0ohJh2gWITG652hP/e2MjEyufUCFyUg6jf28ibbe0eI/C.Qp2','保卫处管理员',2,NULL,'ALL',1,1),
(3,'counselor','$2a$10$T24jItXqLwrfgwNVG9UaDuENLVhw6.Kzgdr1eueorru.h8Cwj011G','计算机学院辅导员',3,1,'DEPT',1,1),
(4,'auditor','$2a$10$YeTwA7nFvUiSJf1puo33feqKAMr3lx5pHKk6VZucFJssbE90E.bDq','学校管理层',4,NULL,'ALL',1,1),
(5,'counselor2','$2a$10$T24jItXqLwrfgwNVG9UaDuENLVhw6.Kzgdr1eueorru.h8Cwj011G','电子信息学院辅导员',3,2,'DEPT',1,1),
(6,'disabled_user','$2a$10$T24jItXqLwrfgwNVG9UaDuENLVhw6.Kzgdr1eueorru.h8Cwj011G','停用账号示例',3,1,'DEPT',1,0);

-- 校区
INSERT INTO campus (id, campus_code, campus_name, sort) VALUES
(1,'MAIN','主校区',1),(2,'EAST','东校区',2),(3,'SOUTH','南校区',3);

-- 楼宇
INSERT INTO building (id, building_code, building_name, campus_id, sort) VALUES
(1,'B01','主校区校门区',1,1),(2,'B02','第一教学楼',1,2),(3,'B03','学生公寓1栋',1,3),(4,'B04','信息实验楼',1,4),
(5,'B05','东区校门区',2,1),(6,'B06','东区教学楼',2,2),(7,'B07','东区学生公寓',2,3),
(8,'B08','南校区校门区',3,1),(9,'B09','南校区实验楼',3,2);

-- 门禁点位
INSERT INTO access_point (id, point_code, point_name, building_id, point_type) VALUES
(1,'P001','主校区南门',1,'GATE'),
(2,'P002','一教东门',2,'TEACHING'),
(3,'P003','一教西门',2,'TEACHING'),
(4,'P004','1栋公寓入口',3,'DORM'),
(5,'P005','信息楼实验室入口',4,'LAB'),
(6,'P006','信息楼大厅',4,'LAB'),
(7,'P007','东区北门',5,'GATE'),
(8,'P008','东教A座入口',6,'TEACHING'),
(9,'P009','东区公寓入口',7,'DORM'),
(10,'P010','南校区正门',8,'GATE'),
(11,'P011','南实验楼入口',9,'LAB');

-- 门禁设备（credential 为演示用上报凭证）
INSERT INTO access_device (id, device_code, device_name, model, point_id, comm_type, credential, status, last_report_time) VALUES
(1,'DEV001','主校区南门-闸机1','ZK-T800',1,'WIRED','cred-dev-001-9f2a',1,NOW()),
(2,'DEV002','一教东门-闸机1','ZK-T800',2,'WIRED','cred-dev-002-7c4b',1,NOW()),
(3,'DEV003','一教西门-闸机1','ZK-T800',3,'WIRED','cred-dev-003-3d9e',1,NOW()),
(4,'DEV004','1栋公寓入口-闸机1','ZK-H600',4,'WIRELESS','cred-dev-004-a8f1',1,NOW()),
(5,'DEV005','信息楼实验室入口-终端','ZK-L200',5,'WIRED','cred-dev-005-5b2c',1,NOW()),
(6,'DEV006','信息楼大厅-闸机1','ZK-T800',6,'WIRED','cred-dev-006-e6d7',1,NOW()),
(7,'DEV007','东区北门-闸机1','ZK-T800',7,'WIRED','cred-dev-007-1a3f',1,NOW()),
(8,'DEV008','东教A座入口-闸机1','ZK-T800',8,'OFFLINE','cred-dev-008-4e8d',1,NOW()),
(9,'DEV009','东区公寓入口-闸机1','ZK-H600',9,'WIRELESS','cred-dev-009-b7c2',1,NOW()),
(10,'DEV010','南校区正门-闸机1','ZK-T800',10,'WIRED','cred-dev-010-2f6a',1,NOW()),
(11,'DEV011','南实验楼入口-终端','ZK-L200',11,'OFFLINE','cred-dev-011-8c5e',1,NOW()),
(12,'DEV012','主校区南门-备用闸机','ZK-T800',1,'WIRED','cred-dev-012-d3a9',0,NULL);

-- 数据字典
INSERT INTO sys_dict (dict_code, dict_name, remark) VALUES
('person_type','人员类别','学生/教职工/访客'),
('pass_mode','通行方式','刷卡/人脸/二维码/身份证'),
('direction','通行方向','进/出'),
('pass_result','通行结果','成功/失败'),
('fail_reason','失败原因','通行失败原因枚举'),
('point_type','点位类型','校门/教学楼/宿舍/实验室'),
('anomaly_type','异常类型','6类异常通行规则'),
('handle_type','处置方式','核实/通知/忽略/误报'),
('comm_type','通信方式','有线/无线/离线导入');

INSERT INTO sys_dict_item (dict_code, item_code, item_name, sort) VALUES
('person_type','STUDENT','学生',1),('person_type','STAFF','教职工',2),('person_type','VISITOR','访客',3),
('pass_mode','CARD','刷卡',1),('pass_mode','FACE','人脸',2),('pass_mode','QRCODE','二维码',3),('pass_mode','IDCARD','身份证',4),
('direction','IN','进',1),('direction','OUT','出',2),
('pass_result','SUCCESS','成功',1),('pass_result','FAIL','失败',2),
('fail_reason','NO_PERMISSION','无权限通行',1),('fail_reason','EXPIRED','卡片过期',2),('fail_reason','VERIFY_FAILED','验证失败',3),('fail_reason','OTHER','其他原因',4),
('point_type','GATE','校门',1),('point_type','TEACHING','教学楼',2),('point_type','DORM','宿舍',3),('point_type','LAB','实验室',4),
('anomaly_type','NO_PERMISSION','无权限通行',1),('anomaly_type','OFF_HOURS','非工作时段通行',2),('anomaly_type','MULTI_FAIL','短时多次验证失败',3),
('anomaly_type','REVERSE_PASS','连续进入/反向通行',4),('anomaly_type','BLACKLIST','黑名单命中',5),('anomaly_type','STRANGER','陌生人员',6),
('handle_type','VERIFY','核实',1),('handle_type','NOTIFY','通知辅导员/保卫',2),('handle_type','IGNORE','忽略',3),('handle_type','FALSE_POSITIVE','标记误报',4),
('comm_type','WIRED','有线',1),('comm_type','WIRELESS','无线',2),('comm_type','OFFLINE','离线导入',3);

-- 查询参数
INSERT INTO sys_param (param_key, param_name, param_value, value_type, remark) VALUES
('default_query_days','默认查询时间跨度(天)','7','NUMBER','通行记录查询未选时间时默认最近N天'),
('max_query_days','最长查询时间跨度(天)','90','NUMBER','超过该跨度阻止查询'),
('trace_max_days','轨迹查询最长天数','31','NUMBER','人员轨迹查询日期跨度上限'),
('stats_max_days','统计查询最长天数','365','NUMBER','统计分析时间范围上限'),
('export_sync_threshold','同步导出条数门槛','10000','NUMBER','超过该条数转异步导出'),
('heartbeat_online_minutes','设备在线判定阈值(分钟)','5','NUMBER','最近上报时间在该阈值内视为在线'),
('log_retain_days','日志保留天数','180','NUMBER','操作与登录日志保留策略，不得低于180天'),
('archive_retention_months','通行记录在线保留月数','12','NUMBER','超过该月数的通行记录按月归档，在线可查询最近12个月'),
('daily_report_enabled','每日汇总定时任务开关','1','NUMBER','1=开启 0=关闭'),
('reconcile_gap_minutes','对账缺失判定间隔(分钟)','30','NUMBER','对账时不连续时间段超过该间隔视为缺失'),
('batch_report_max','单次上报批量上限','10000','NUMBER','批量上报接口单次最大事件数');

-- 异常规则（6类）
INSERT INTO anomaly_rule (id, rule_code, rule_type, rule_name, point_ids, threshold_count, threshold_minutes, start_time, end_time, enabled, priority, remark) VALUES
(1,'R001','NO_PERMISSION','无权限通行','',NULL,NULL,NULL,NULL,1,10,'通行结果为失败且失败原因为无权限通行'),
(2,'R002','OFF_HOURS','非工作时段通行','',NULL,NULL,'22:00','06:00',1,20,'在设定非工作时段内的通行行为'),
(3,'R003','MULTI_FAIL','短时多次验证失败','',3,5,NULL,NULL,1,30,'同一人员N分钟内验证失败达到阈值次数'),
(4,'R004','REVERSE_PASS','连续进入/反向通行','',NULL,60,NULL,NULL,1,40,'同一人员同一门禁点位连续同向通行（连续进入或连续离开）'),
(5,'R005','BLACKLIST','黑名单命中','',NULL,NULL,NULL,NULL,1,50,'关注名单有效期内的人员通行'),
(6,'R006','STRANGER','陌生人员','',NULL,NULL,NULL,NULL,1,60,'无法匹配到系统人员信息的通行记录');
