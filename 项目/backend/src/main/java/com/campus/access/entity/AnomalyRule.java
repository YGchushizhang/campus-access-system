package com.campus.access.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("anomaly_rule")
public class AnomalyRule {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String ruleCode;
    private String ruleType;
    private String ruleName;
    private String pointIds;
    private Integer thresholdCount;
    private Integer thresholdMinutes;
    private String startTime;
    private String endTime;
    private Integer enabled;
    private Integer priority;
    private String remark;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
