package cn.edu.sdu.assistant.reminder.channel;

import cn.edu.sdu.assistant.user.entity.User;
import cn.edu.sdu.assistant.user.mapper.UserMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 邮件推送渠道：Spring Boot 邮件配置完整时启用，缺失时 supports 返回 false。
 * 真实发送逻辑留作接入企业邮箱或 SMTP 后补；当前仅做配置占位与日志。
 */
@Slf4j
@Component
public class EmailPushChannel implements ExternalPushChannel {

    private final UserMapper users;

    @Value("${app.reminder.email.smtp-host:}")
    private String smtpHost;
    @Value("${app.reminder.email.smtp-port:0}")
    private int smtpPort;
    @Value("${app.reminder.email.username:}")
    private String username;
    @Value("${app.reminder.email.password:}")
    private String password;
    @Value("${app.reminder.email.enabled:false}")
    private boolean enabled;

    public EmailPushChannel(UserMapper users) {
        this.users = users;
    }

    @Override
    public String channelId() { return "EMAIL"; }

    @Override
    public boolean supports() {
        return enabled && !smtpHost.isBlank() && smtpPort > 0 && !username.isBlank() && !password.isBlank();
    }

    @Override
    public void push(Long userId, String title, String body) {
        User user = users.selectById(userId);
        if (user == null) { log.debug("邮件推送：用户 {} 不存在，跳过", userId); return; }
        String email = user.getEmail();
        if (email == null || email.isBlank()) { log.debug("邮件推送：用户 {} 未填写邮箱，跳过", userId); return; }
        // TODO: 接入实际 SMTP 发送，当前仅记录占位
        log.info("[EMAIL-PUSH] to={} title={}", email, title);
    }
}
