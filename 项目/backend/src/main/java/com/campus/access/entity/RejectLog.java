package com.campus.access.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("reject_log")
public class RejectLog {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String deviceCode;
    private String eventId;
    private String reason;
    private String rawPayload;
    private LocalDateTime createdAt;
}
