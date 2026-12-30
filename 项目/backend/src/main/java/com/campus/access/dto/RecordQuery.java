package com.campus.access.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class RecordQuery {
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private String name;
    private String personCode;
    private Long deptId;
    private Long campusId;
    private Long buildingId;
    private Long pointId;
    private String direction;
    private String passMode;
    private String passResult;
    private String failReason;
    private String status;
    private String source;
    private Long personId;
    /** 由服务端根据白名单生成，如 r.pass_time DESC, r.id DESC */
    private String orderBy;
    private String sortKind;
    private Boolean sortDesc;
    // 以下为原始请求参数（用于保存查询方案/导出条件还原）
    private String startTimeStr;
    private String endTimeStr;
}
