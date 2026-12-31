package com.campus.access.task;

import com.campus.access.service.ArchiveService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class ArchiveTask {

    private final ArchiveService archiveService;

    @Scheduled(cron = "0 30 1 1 * ?")
    public void archivePassRecordsMonthly() {
        try {
            int count = archiveService.archivePassRecords();
            log.info("monthly pass record archive finished: {}", count);
        } catch (Exception e) {
            log.error("monthly pass record archive failed: {}", e.getMessage());
        }
    }

    @Scheduled(cron = "0 0 2 * * ?")
    public void archiveLogsDaily() {
        try {
            archiveService.archiveLogs();
        } catch (Exception e) {
            log.error("log archive failed: {}", e.getMessage());
        }
    }
}
