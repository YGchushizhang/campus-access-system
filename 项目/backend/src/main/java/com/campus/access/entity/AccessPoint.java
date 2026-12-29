package com.campus.access.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("access_point")
public class AccessPoint {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String pointCode;
    private String pointName;
    private Long buildingId;
    private String pointType;
    private Integer status;
    private LocalDateTime createdAt;
    @TableField(exist = false)
    private String buildingName;
    @TableField(exist = false)
    private Long campusId;
    @TableField(exist = false)
    private String campusName;
}
