package cn.edu.sdu.assistant.information.service;

import cn.edu.sdu.assistant.common.security.UserContext;
import cn.edu.sdu.assistant.information.entity.Notification;
import cn.edu.sdu.assistant.information.entity.UserNotificationPref;
import cn.edu.sdu.assistant.information.mapper.NotificationMapper;
import cn.edu.sdu.assistant.information.mapper.UserNotificationPrefMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class NotificationService {
    private final NotificationMapper mapper;
    private final UserNotificationPrefMapper prefs;

    /** 站内通知推送；按用户偏好过滤——关闭「新信息通知」时不写入 INFORMATION 类通知 */
    public void push(Long userId, String type, String title, String body, String businessType, Long businessId) {
        if ("INFORMATION".equals(type) && !informationNewEnabled(userId)) return;
        Notification notification = new Notification();
        notification.setUserId(userId);
        notification.setType(type);
        notification.setTitle(title);
        notification.setBody(body);
        notification.setBusinessType(businessType);
        notification.setBusinessId(businessId);
        mapper.insert(notification);
    }

    public Map<String, Object> preferences() {
        UserNotificationPref pref = prefs.selectById(UserContext.requireUserId());
        return Map.of("informationNew", pref == null || pref.getInformationNew() == null || pref.getInformationNew() == 1);
    }

    public Map<String, Object> savePreferences(boolean informationNew) {
        Long userId = UserContext.requireUserId();
        UserNotificationPref pref = prefs.selectById(userId);
        if (pref == null) {
            pref = new UserNotificationPref();
            pref.setUserId(userId);
        }
        pref.setInformationNew(informationNew ? 1 : 0);
        if (pref.getUpdatedAt() == null) prefs.insert(pref);
        else prefs.updateById(pref);
        return Map.of("informationNew", informationNew);
    }

    private boolean informationNewEnabled(Long userId) {
        UserNotificationPref pref = prefs.selectById(userId);
        return pref == null || pref.getInformationNew() == null || pref.getInformationNew() == 1;
    }

    public List<Notification> list(boolean unreadOnly, int limit) {
        var query = Wrappers.<Notification>lambdaQuery()
                .eq(Notification::getUserId, UserContext.requireUserId())
                .orderByDesc(Notification::getCreatedAt);
        if (unreadOnly) query.isNull(Notification::getReadAt);
        query.last("LIMIT " + Math.min(100, Math.max(1, limit)));
        return mapper.selectList(query);
    }

    public long unreadCount() {
        return mapper.selectCount(Wrappers.<Notification>lambdaQuery()
                .eq(Notification::getUserId, UserContext.requireUserId())
                .isNull(Notification::getReadAt));
    }

    public void markRead(Long id) {
        Notification notification = mapper.selectById(id);
        if (notification == null || !UserContext.requireUserId().equals(notification.getUserId())) return;
        if (notification.getReadAt() == null) {
            notification.setReadAt(LocalDateTime.now());
            mapper.updateById(notification);
        }
    }

    public void markAllRead() {
        Notification patch = new Notification();
        patch.setReadAt(LocalDateTime.now());
        mapper.update(patch, Wrappers.<Notification>lambdaUpdate()
                .eq(Notification::getUserId, UserContext.requireUserId())
                .isNull(Notification::getReadAt));
    }

    public void markBusinessRead(String businessType, Long businessId) {
        Notification patch = new Notification();
        patch.setReadAt(LocalDateTime.now());
        mapper.update(patch, Wrappers.<Notification>lambdaUpdate()
                .eq(Notification::getUserId, UserContext.requireUserId())
                .eq(Notification::getBusinessType, businessType)
                .eq(Notification::getBusinessId, businessId)
                .isNull(Notification::getReadAt));
    }
}
