package com.campus.access.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("person")
public class Person {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String name;
    private String personType;
    private String studentNo;
    private String staffNo;
    private String idCard;
    private String phone;
    private String cardNo;
    private Long deptId;
    private LocalDate validFrom;
    private LocalDate validTo;
    private Integer status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    @TableField(exist = false)
    private String deptName;
    @TableField(exist = false)
    private String personNo;
    @TableField(exist = false)
    private Integer recordCount;
}
