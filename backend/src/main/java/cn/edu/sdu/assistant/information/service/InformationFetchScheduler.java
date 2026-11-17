package cn.edu.sdu.assistant.information.service;

import cn.edu.sdu.assistant.information.entity.InformationSource;
import cn.edu.sdu.assistant.information.mapper.InformationSourceMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

@Component
@Slf4j
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.information.fetch-enabled", havingValue = "true", matchIfMissing = true)
public class InformationFetchScheduler {
    private final InformationSourceMapper sources;
    private final InformationFetchService fetchService;

    @Scheduled(cron = "${app.information.fetch-cron:0 0 8,20 * * *}")
    public void run() {
        // 只抓取已到期的启用来源：按 next_fetch_at 频率控制，失败来源按退避时间自动重试
        List<InformationSource> due = sources.selectList(Wrappers.<InformationSource>lambdaQuery()
                .eq(InformationSource::getEnabled, 1)
                .eq(InformationSource::getSourceType, "WEB")
                .and(w -> w.isNull(InformationSource::getNextFetchAt)
                        .or().le(InformationSource::getNextFetchAt, LocalDateTime.now())));
        for (InformationSource source : due) {
            try {
                fetchService.fetch(source);
            } catch (Exception e) {
                log.warn("定时抓取来源 {} 失败：{}", source.getId(), e.getMessage());
            }
        }
    }
}
