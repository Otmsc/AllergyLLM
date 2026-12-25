-- DEC-105：用药计划提醒偏好（网站系统通知 / 安卓本地通知与闹钟共用）
ALTER TABLE medication_plan
  ADD COLUMN reminder_enabled TINYINT(1) NOT NULL DEFAULT 1 COMMENT '是否开启应用内提醒（1 开 / 0 关）',
  ADD COLUMN alarm_enabled TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否已一键设置手机闹钟（安卓端）';
