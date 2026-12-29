package com.campus.access.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class RecordVO {
    private Long id;
    private String eventId;
    private Long deviceId;
    private String deviceCode;
    private String deviceName;
    private Long pointId;
    private String pointName;
    private String pointType;
    private Long buildingId;
    private String buildingName;
    private Long campusId;
    private String campusName;
    private Long deptId;
    private String deptName;
    private Long personId;
    private String personName;
    private String personType;
    private String personNo;
    private String studentNo;
    private String staffNo;
    private String idCard;
    private String phone;
    private String cardNo;
    private String personKey;
    private LocalDateTime passTime;
    private String direction;
    private String passMode;
    private String passResult;
    private String failReason;
    private String snapshotUrl;
    private String status;
    private String source;
    private String handleOpinion;
    private String handleUser;
    private LocalDateTime handleTime;
    private LocalDateTime createdAt;
}
