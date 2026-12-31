package com.campus.access.mapper;

import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public interface StatsMapper {

    Long countTotal(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end,
                    @Param("campusId") Long campusId, @Param("buildingId") Long buildingId,
                    @Param("pointId") Long pointId, @Param("deptId") Long deptId);

    Long countGatePass(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end,
                       @Param("direction") String direction, @Param("campusId") Long campusId,
                       @Param("buildingId") Long buildingId, @Param("pointId") Long pointId,
                       @Param("deptId") Long deptId);

    Long countOnCampus(@Param("since") LocalDateTime since, @Param("campusId") Long campusId,
                       @Param("deptId") Long deptId);

    Long countAnomaly(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end,
                      @Param("campusId") Long campusId, @Param("buildingId") Long buildingId,
                      @Param("pointId") Long pointId, @Param("deptId") Long deptId);

    List<Map<String, Object>> selectAnomalyTypeCounts(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end,
                                                      @Param("campusId") Long campusId, @Param("buildingId") Long buildingId,
                                                      @Param("pointId") Long pointId, @Param("deptId") Long deptId);

    List<Map<String, Object>> selectGroup(@Param("dim") String dim, @Param("fmt") String fmt,
                                          @Param("start") LocalDateTime start, @Param("end") LocalDateTime end,
                                          @Param("campusId") Long campusId, @Param("buildingId") Long buildingId,
                                          @Param("pointId") Long pointId, @Param("deptId") Long deptId);

    List<Map<String, Object>> selectAnomalyGroup(@Param("fmt") String fmt,
                                                 @Param("start") LocalDateTime start, @Param("end") LocalDateTime end,
                                                 @Param("campusId") Long campusId, @Param("buildingId") Long buildingId,
                                                 @Param("pointId") Long pointId, @Param("deptId") Long deptId);
}
