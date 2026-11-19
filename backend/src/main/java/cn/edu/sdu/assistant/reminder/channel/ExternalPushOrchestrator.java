package cn.edu.sdu.assistant.reminder.channel;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 外部推送编排器：遍历所有可用的 ExternalPushChannel，广播同一条提醒。
 * 单个渠道失败不阻断其他渠道；全部渠道都不可用时静默跳过。
 */
@Slf4j
@Component
public class ExternalPushOrchestrator {

    private final List<ExternalPushChannel> channels;

    public ExternalPushOrchestrator(List<ExternalPushChannel> channels) {
        this.channels = channels == null ? List.of() : channels;
    }

    /** 向所有可用渠道推送，返回成功的渠道数 */
    public int push(Long userId, String title, String body) {
        int sent = 0;
        for (ExternalPushChannel channel : channels) {
            if (!channel.supports()) continue;
            try {
                channel.push(userId, title, body);
                sent++;
            } catch (Exception e) {
                log.warn("外部推送渠道 {} 失败：{}", channel.channelId(), e.getMessage());
            }
        }
        return sent;
    }

    /** 当前可用的渠道，供健康检查与 UI 展示 */
    public List<String> availableChannels() {
        List<String> out = new ArrayList<>();
        for (ExternalPushChannel channel : channels) {
            if (channel.supports()) out.add(channel.channelId());
        }
        return out;
    }
}
