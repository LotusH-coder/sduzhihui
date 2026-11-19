package cn.edu.sdu.assistant.reminder.channel;

/**
 * 外部提醒渠道抽象：站内通知之外的推送通道（邮件、移动端系统推送、短信等）。
 * 每个实现负责判断自身是否可用（supports），不可用时被编排器跳过，不影响站内通知。
 * 编排器会把同一条提醒广播给所有支持的渠道，互不阻塞。
 */
public interface ExternalPushChannel {

    /** 渠道标识，用于日志与配置 */
    String channelId();

    /** 当前配置是否足以启用该渠道；返回 false 时编排器不会调用 push */
    boolean supports();

    /** 向指定用户推送提醒；失败时抛异常由编排器捕获，不中断其他渠道 */
    void push(Long userId, String title, String body);
}
