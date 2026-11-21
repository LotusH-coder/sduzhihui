package cn.edu.sdu.assistant.reminder.channel;

import cn.edu.sdu.assistant.user.entity.User;
import cn.edu.sdu.assistant.user.mapper.UserMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/**
 * 邮件推送渠道。
 *
 * 可用条件（supports）：
 *  - app.reminder.email.enabled=true
 *  - 且 Spring 已装配 JavaMailSender（即配置了 spring.mail.host 等 SMTP 参数）
 * 任一条件不满足即视为不可用，由编排器跳过，不影响站内通知。
 *
 * 发送失败只记录告警日志，不向上抛出，避免单个用户的邮件问题影响其他渠道。
 */
@Slf4j
@Component
public class EmailPushChannel implements ExternalPushChannel {

    private final UserMapper users;
    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final boolean enabled;
    private final String from;
    private final String smtpHost;

    public EmailPushChannel(UserMapper users,
                            ObjectProvider<JavaMailSender> mailSenderProvider,
                            @Value("${app.reminder.email.enabled:false}") boolean enabled,
                            @Value("${app.reminder.email.from:${spring.mail.username:}}") String from,
                            @Value("${spring.mail.host:}") String smtpHost) {
        this.users = users;
        this.mailSenderProvider = mailSenderProvider;
        this.enabled = enabled;
        this.from = from;
        this.smtpHost = smtpHost;
    }

    @Override
    public String channelId() { return "EMAIL"; }

    @Override
    public boolean supports() {
        // 注意：spring.mail.host 为空字符串时 Spring 仍会装配 JavaMailSender，因此必须显式校验 host
        return enabled && smtpHost != null && !smtpHost.isBlank()
                && mailSenderProvider.getIfAvailable() != null;
    }

    @Override
    public void push(Long userId, String title, String body) {
        JavaMailSender sender = mailSenderProvider.getIfAvailable();
        if (sender == null) { log.debug("邮件推送：未配置 JavaMailSender，跳过 userId={}", userId); return; }
        User user = users.selectById(userId);
        if (user == null) { log.debug("邮件推送：用户 {} 不存在，跳过", userId); return; }
        String email = user.getEmail();
        if (email == null || email.isBlank()) { log.debug("邮件推送：用户 {} 未填写邮箱，跳过", userId); return; }

        SimpleMailMessage message = new SimpleMailMessage();
        if (from != null && !from.isBlank()) message.setFrom(from);
        message.setTo(email);
        message.setSubject("【山大个人信息助手】" + title);
        message.setText(body);
        try {
            sender.send(message);
            log.info("邮件推送成功：to={} title={}", email, title);
        } catch (MailException ex) {
            // 单封邮件失败不影响站内通知与其他渠道，只记录告警便于排查
            log.warn("邮件推送失败：to={} title={} 原因={}", email, title, ex.getMessage());
        }
    }
}
