package com.campus.access.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("watch_list")
public class WatchList {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long personId;
    private String personName;
    private String personNo;
    private Long deptId;
    private String reason;
    private LocalDateTime validFrom;
    private LocalDateTime validTo;
    private String status;
    private String remark;
    private String createdBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    @TableField(exist = false)
    private String deptName;
}
