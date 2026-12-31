package com.campus.access.mapper;

import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface LogArchiveMapper {

    List<Long> selectOperationIds(@Param("cutoff") LocalDateTime cutoff, @Param("limit") int limit);

    int copyOperationByIds(@Param("ids") List<Long> ids);

    int deleteOperationByIds(@Param("ids") List<Long> ids);

    List<Long> selectLoginIds(@Param("cutoff") LocalDateTime cutoff, @Param("limit") int limit);

    int copyLoginByIds(@Param("ids") List<Long> ids);

    int deleteLoginByIds(@Param("ids") List<Long> ids);
}
