package com.campus.access.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("anomaly_record")
public class AnomalyRecord {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String anomalyNo;
    private Long ruleId;
    private String ruleType;
    private Long recordId;
    private String eventId;
    private Long personId;
    private String personName;
    private Long deptId;
    private Long pointId;
    private String pointName;
    private LocalDateTime occurTime;
    private String level;
    private String status;
    private String handleType;
    private String handleOpinion;
    private Long handleUserId;
    private String handleUserName;
    private LocalDateTime handleTime;
    private String changeReason;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
