package com.campus.access.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("building")
public class Building {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String buildingCode;
    private String buildingName;
    private Long campusId;
    private Integer status;
    private Integer sort;
    private LocalDateTime createdAt;
    @TableField(exist = false)
    private String campusName;
}
