package cn.edu.sdu.assistant.information.controller;

import cn.edu.sdu.assistant.common.model.ApiResponse;
import cn.edu.sdu.assistant.information.entity.Notification;
import cn.edu.sdu.assistant.information.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/notifications")
@RequiredArgsConstructor
public class NotificationController {
    private final NotificationService service;

    @GetMapping
    public ApiResponse<List<Notification>> list(@RequestParam(defaultValue = "false") boolean unreadOnly,
                                                @RequestParam(defaultValue = "20") int limit) {
        return ApiResponse.ok(service.list(unreadOnly, limit));
    }

    @GetMapping("/unread-count")
    public ApiResponse<Map<String, Object>> unreadCount() {
        return ApiResponse.ok(Map.of("count", service.unreadCount()));
    }

    /** 当前用户的通知偏好（未设置时返回默认值，全部开启） */
    @GetMapping("/preferences")
    public ApiResponse<Map<String, Object>> preferences() {
        return ApiResponse.ok(service.preferences());
    }

    @PutMapping("/preferences")
    public ApiResponse<Map<String, Object>> savePreferences(@RequestBody NotificationPreferenceRequest request) {
        return ApiResponse.ok(service.savePreferences(Boolean.TRUE.equals(request.informationNew())));
    }

    @PutMapping("/{id}/read")
    public ApiResponse<Void> read(@PathVariable Long id) {
        service.markRead(id);
        return ApiResponse.ok(null);
    }

    @PutMapping("/read-all")
    public ApiResponse<Void> readAll() {
        service.markAllRead();
        return ApiResponse.ok(null);
    }
}
