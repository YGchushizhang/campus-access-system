package com.campus.access.service;

import com.campus.access.mapper.LogArchiveMapper;
import com.campus.access.mapper.PassRecordArchiveMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class ArchiveService {

    private static final int BATCH_SIZE = 2000;
    private static final int MIN_LOG_RETAIN_DAYS = 180;

    private final PassRecordArchiveMapper passRecordArchiveMapper;
    private final LogArchiveMapper logArchiveMapper;
    private final ParamService paramService;
    private final TransactionTemplate transactionTemplate;

    public int archivePassRecords() {
        int months = Math.max(1, paramService.getInt("archive_retention_months", 12));
        LocalDateTime cutoff = LocalDate.now().withDayOfMonth(1).atStartOfDay().minusMonths(months);
        int total = 0;
        while (true) {
            Integer copied = transactionTemplate.execute(status -> {
                List<Long> ids = passRecordArchiveMapper.selectArchiveIds(cutoff, BATCH_SIZE);
                if (ids.isEmpty()) {
                    return 0;
                }
                passRecordArchiveMapper.copyByIds(ids);
                passRecordArchiveMapper.deleteByIds(ids);
                return ids.size();
            });
            int n = copied == null ? 0 : copied;
            total += n;
            if (n < BATCH_SIZE) {
                break;
            }
        }
        if (total > 0) {
            log.info("pass records archived: {} cutoff={}", total, cutoff);
        }
        return total;
    }

    public Map<String, Object> archiveLogs() {
        int retainDays = paramService.getInt("log_retain_days", MIN_LOG_RETAIN_DAYS);
        if (retainDays < MIN_LOG_RETAIN_DAYS) {
            log.warn("log_retain_days={} is lower than {}, fallback to {}", retainDays, MIN_LOG_RETAIN_DAYS, MIN_LOG_RETAIN_DAYS);
            retainDays = MIN_LOG_RETAIN_DAYS;
        }
        LocalDateTime cutoff = LocalDateTime.now().minusDays(retainDays);
        int operationArchived = archiveOperationLogs(cutoff);
        int loginArchived = archiveLoginLogs(cutoff);
        if (operationArchived > 0 || loginArchived > 0) {
            log.info("logs archived: operation={} login={} cutoff={}", operationArchived, loginArchived, cutoff);
        }
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("operationArchived", operationArchived);
        res.put("loginArchived", loginArchived);
        res.put("retainDays", retainDays);
        res.put("cutoff", cutoff);
        return res;
    }

    private int archiveOperationLogs(LocalDateTime cutoff) {
        int total = 0;
        while (true) {
            Integer copied = transactionTemplate.execute(status -> {
                List<Long> ids = logArchiveMapper.selectOperationIds(cutoff, BATCH_SIZE);
                if (ids.isEmpty()) {
                    return 0;
                }
                logArchiveMapper.copyOperationByIds(ids);
                logArchiveMapper.deleteOperationByIds(ids);
                return ids.size();
            });
            int n = copied == null ? 0 : copied;
            total += n;
            if (n < BATCH_SIZE) {
                break;
            }
        }
        return total;
    }

    private int archiveLoginLogs(LocalDateTime cutoff) {
        int total = 0;
        while (true) {
            Integer copied = transactionTemplate.execute(status -> {
                List<Long> ids = logArchiveMapper.selectLoginIds(cutoff, BATCH_SIZE);
                if (ids.isEmpty()) {
                    return 0;
                }
                logArchiveMapper.copyLoginByIds(ids);
                logArchiveMapper.deleteLoginByIds(ids);
                return ids.size();
            });
            int n = copied == null ? 0 : copied;
            total += n;
            if (n < BATCH_SIZE) {
                break;
            }
        }
        return total;
    }
}
