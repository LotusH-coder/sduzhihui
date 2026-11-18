package cn.edu.sdu.assistant.reminder.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * 每分钟扫描一次到点提醒并生成站内通知。
 * 可通过 app.reminder.push-enabled=false 关闭（测试环境默认关闭）。
 */
@Component
@Slf4j
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.reminder.push-enabled", havingValue = "true", matchIfMissing = true)
public class ReminderScheduler {

    private final ReminderPushService pushService;

    @Scheduled(cron = "${app.reminder.push-cron:0 * * * * *}")
    public void run() {
        try {
            int pushed = pushService.pushDue(LocalDateTime.now());
            if (pushed > 0) log.info("到点提醒推送完成，共 {}", pushed);
        } catch (Exception e) {
            log.warn("到点提醒推送失败：{}", e.getMessage());
        }
    }
}
