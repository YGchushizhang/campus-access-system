package com.campus.access.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("reconcile_pending")
public class ReconcilePending {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long deviceId;
    private String deviceCode;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private Integer gapMinutes;
    private String status;
    private Integer notified;
    private LocalDateTime notifyTime;
    private String notifyTarget;
    private String remark;
    private LocalDateTime handledAt;
    private String handledBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
