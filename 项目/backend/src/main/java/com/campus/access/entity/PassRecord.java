package com.campus.access.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("pass_record")
public class PassRecord {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String eventId;
    private Long deviceId;
    private String deviceCode;
    private Long pointId;
    private Long buildingId;
    private Long campusId;
    private Long deptId;
    private Long personId;
    private String personKey;
    private String personName;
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
