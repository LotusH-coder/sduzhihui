package cn.edu.sdu.assistant.reminder.channel;

import cn.edu.sdu.assistant.user.entity.User;
import cn.edu.sdu.assistant.user.mapper.UserMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 邮件推送渠道单元测试：覆盖开关、配置缺失、正常发送、无邮箱与发送失败等场景。 */
class EmailPushChannelTest {

    private final UserMapper users = mock(UserMapper.class);
    private final JavaMailSender sender = mock(JavaMailSender.class);

    @SuppressWarnings("unchecked")
    private ObjectProvider<JavaMailSender> provider(JavaMailSender value) {
        ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    private EmailPushChannel channel(boolean enabled, String host, JavaMailSender mailSender) {
        return new EmailPushChannel(users, provider(mailSender), enabled, "noreply@sdu.edu.cn", host);
    }

    private User userWithEmail(String email) {
        User user = new User();
        user.setId(7L);
        user.setEmail(email);
        return user;
    }

    @Test
    void 未启用时不可用且不发送() {
        EmailPushChannel channel = channel(false, "smtp.sdu.edu.cn", sender);

        assertFalse(channel.supports());
        channel.push(7L, "待办提醒", "明天截止");
        verify(sender, never()).send(any(SimpleMailMessage.class));
    }

    @Test
    void 未配置SMTP主机时不可用() {
        // spring.mail.host 为空字符串时 Spring 仍会装配 JavaMailSender，必须显式校验
        EmailPushChannel channel = channel(true, "", sender);

        assertFalse(channel.supports());
        channel.push(7L, "待办提醒", "明天截止");
        verify(sender, never()).send(any(SimpleMailMessage.class));
    }

    @Test
    void 未装配JavaMailSender时不可用() {
        EmailPushChannel channel = channel(true, "smtp.sdu.edu.cn", null);

        assertFalse(channel.supports());
    }

    @Test
    void 配置完整时发送邮件() {
        when(users.selectById(7L)).thenReturn(userWithEmail("student@sdu.edu.cn"));
        EmailPushChannel channel = channel(true, "smtp.sdu.edu.cn", sender);

        assertTrue(channel.supports());
        channel.push(7L, "待办提醒", "《高等数学》作业明天截止");

        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(sender).send(captor.capture());
        SimpleMailMessage message = captor.getValue();
        assertEquals("student@sdu.edu.cn", message.getTo()[0]);
        assertEquals("noreply@sdu.edu.cn", message.getFrom());
        assertEquals("【山大个人信息助手】待办提醒", message.getSubject());
        assertEquals("《高等数学》作业明天截止", message.getText());
    }

    @Test
    void 用户未填写邮箱时不发送() {
        when(users.selectById(7L)).thenReturn(userWithEmail("  "));
        EmailPushChannel channel = channel(true, "smtp.sdu.edu.cn", sender);

        channel.push(7L, "待办提醒", "明天截止");
        verify(sender, never()).send(any(SimpleMailMessage.class));
    }

    @Test
    void 发送失败不向上抛出() {
        when(users.selectById(7L)).thenReturn(userWithEmail("student@sdu.edu.cn"));
        doThrow(new MailSendException("SMTP 连接超时")).when(sender).send(any(SimpleMailMessage.class));
        EmailPushChannel channel = channel(true, "smtp.sdu.edu.cn", sender);

        // 单封邮件失败只记录告警，不能影响站内通知与其他渠道
        channel.push(7L, "待办提醒", "明天截止");
        verify(sender).send(any(SimpleMailMessage.class));
    }
}
