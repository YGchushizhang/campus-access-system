package com.campus.access.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("report_summary")
public class ReportSummary {
    @TableId(type = IdType.AUTO)
    private Long id;
    private LocalDate reportDate;
    private String reportType;
    private String fileName;
    private String filePath;
    private String summaryJson;
    private Integer version;
    private String triggeredBy;
    private String status;
    private String errorMsg;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
