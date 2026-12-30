package com.campus.access.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campus.access.dto.RecordQuery;
import com.campus.access.dto.RecordVO;
import com.campus.access.entity.PassRecord;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface PassRecordMapper extends BaseMapper<PassRecord> {

    Page<RecordVO> selectRecordPage(Page<?> page, @Param("q") RecordQuery q);

    long selectRecordCount(@Param("q") RecordQuery q);

    List<RecordVO> selectRecordAfter(@Param("q") RecordQuery q, @Param("cursorTime") LocalDateTime cursorTime,
                                     @Param("cursorId") Long cursorId, @Param("limit") long limit);

    List<RecordVO> selectRecordList(@Param("q") RecordQuery q, @Param("offset") int offset, @Param("limit") int limit);

    RecordVO selectRecordDetail(@Param("id") Long id);

    List<RecordVO> selectNearby(@Param("deviceId") Long deviceId, @Param("passTime") LocalDateTime passTime,
                                @Param("excludeId") Long excludeId);

    List<RecordVO> selectTrace(@Param("personId") Long personId, @Param("start") LocalDateTime start,
                               @Param("end") LocalDateTime end);

    PassRecord selectLastByPersonPoint(@Param("personId") Long personId, @Param("pointId") Long pointId,
                                       @Param("before") LocalDateTime before, @Param("excludeId") Long excludeId);

    int countFailInWindow(@Param("personId") Long personId, @Param("start") LocalDateTime start,
                          @Param("end") LocalDateTime end);
}
