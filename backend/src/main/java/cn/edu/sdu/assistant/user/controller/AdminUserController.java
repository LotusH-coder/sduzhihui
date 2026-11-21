package cn.edu.sdu.assistant.user.controller;

import cn.edu.sdu.assistant.common.model.ApiResponse;
import cn.edu.sdu.assistant.user.dto.AdminUserCreateRequest;
import cn.edu.sdu.assistant.user.dto.AdminUserStatusRequest;
import cn.edu.sdu.assistant.user.dto.AdminUserView;
import cn.edu.sdu.assistant.user.service.AdminUserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 管理端：学生账号新增与启用/停用 */
@RestController
@RequestMapping("/admin/users")
@RequiredArgsConstructor
public class AdminUserController {
    private final AdminUserService service;

    @GetMapping
    public ApiResponse<List<AdminUserView>> list(@RequestParam(required = false) String keyword,
                                                 @RequestParam(required = false) String role,
                                                 @RequestParam(required = false) Long collegeId) {
        return ApiResponse.ok(service.list(keyword, role, collegeId));
    }

    @PostMapping
    public ApiResponse<AdminUserView> create(@Valid @RequestBody AdminUserCreateRequest request) {
        return ApiResponse.ok(service.createStudent(request));
    }

    @PutMapping("/{id}/status")
    public ApiResponse<AdminUserView> updateStatus(@PathVariable Long id,
                                                   @Valid @RequestBody AdminUserStatusRequest request) {
        return ApiResponse.ok(service.updateStatus(id, request));
    }
}
