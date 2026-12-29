package com.campus.access.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("access_device")
public class AccessDevice {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String deviceCode;
    private String deviceName;
    private String model;
    private Long pointId;
    private String commType;
    private String credential;
    private Integer status;
    private LocalDateTime lastReportTime;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    @TableField(exist = false)
    private String pointName;
    @TableField(exist = false)
    private String buildingName;
    @TableField(exist = false)
    private String campusName;
    @TableField(exist = false)
    private Boolean online;
}
