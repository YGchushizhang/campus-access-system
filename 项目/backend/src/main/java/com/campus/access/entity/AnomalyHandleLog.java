package com.campus.access.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("anomaly_handle_log")
public class AnomalyHandleLog {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long anomalyId;
    private String action;
    private String handleType;
    private String opinion;
    private String changeReason;
    private Long operatorId;
    private String operatorName;
    private LocalDateTime createdAt;
}
