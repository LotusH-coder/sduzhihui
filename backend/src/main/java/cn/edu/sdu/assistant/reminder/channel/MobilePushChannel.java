package cn.edu.sdu.assistant.reminder.channel;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 移动端系统推送渠道（uni-app 原生通知，依赖厂商推送服务）。
 * 当前仅做配置占位，待接入小米推送/华为推送/苹果 APNs 等 SDK 后补真实发送。
 * 缺少密钥时 supports 返回 false，不影响站内通知与邮件渠道。
 */
@Slf4j
@Component
public class MobilePushChannel implements ExternalPushChannel {

    @Value("${app.reminder.mobile.enabled:false}")
    private boolean enabled;
    @Value("${app.reminder.mobile.vendor:}")
    private String vendor;
    @Value("${app.reminder.mobile.app-key:}")
    private String appKey;
    @Value("${app.reminder.mobile.app-secret:}")
    private String appSecret;

    @Override
    public String channelId() { return "MOBILE"; }

    @Override
    public boolean supports() {
        return enabled && !vendor.isBlank() && !appKey.isBlank() && !appSecret.isBlank();
    }

    @Override
    public void push(Long userId, String title, String body) {
        // TODO: 接入 uni-app 原生推送或厂商 SDK；需要设备 token 映射表（token 需在登录/登出时维护）
        log.info("[MOBILE-PUSH] userId={} title={} (占位实现)", userId, title);
    }
}
