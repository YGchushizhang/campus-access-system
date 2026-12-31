package com.campus.access.mapper;

import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface PassRecordArchiveMapper {

    List<Long> selectArchiveIds(@Param("cutoff") LocalDateTime cutoff, @Param("limit") int limit);

    int copyByIds(@Param("ids") List<Long> ids);

    int deleteByIds(@Param("ids") List<Long> ids);

    long countArchive();
}
