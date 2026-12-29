package com.campus.access.task;

import com.campus.access.service.ParamService;
import com.campus.access.service.StatsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/**
 * 每日定时汇总任务：默认每天 00:05 生成前一日汇总，可通过参数 daily_report_enabled 开关。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DailyReportTask {

    private final StatsService statsService;
    private final ParamService paramService;

    @Scheduled(cron = "0 5 0 * * ?")
    public void generateYesterday() {
        if (paramService.getInt("daily_report_enabled", 1) != 1) {
            return;
        }
        LocalDate yesterday = LocalDate.now().minusDays(1);
        try {
            statsService.generateDaily(yesterday, "AUTO");
            log.info("daily report generated: {}", yesterday);
        } catch (Exception e) {
            log.error("daily report generate failed: {}", e.getMessage());
        }
    }
}
