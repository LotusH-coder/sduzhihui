package cn.edu.sdu.assistant.user.controller;
import cn.edu.sdu.assistant.common.model.ApiResponse; import cn.edu.sdu.assistant.user.dto.*; import cn.edu.sdu.assistant.user.service.AuthService; import jakarta.validation.Valid; import lombok.RequiredArgsConstructor; import org.springframework.web.bind.annotation.*;
@RestController @RequestMapping("/auth") @RequiredArgsConstructor
public class AuthController {
    private final AuthService authService;
    @PostMapping("/login") public ApiResponse<LoginResponse> login(@Valid @RequestBody LoginRequest request){ return ApiResponse.ok(authService.login(request)); }
    /** 刷新访问令牌：旧刷新令牌轮换撤销 */
    @PostMapping("/refresh") public ApiResponse<LoginResponse> refresh(@Valid @RequestBody RefreshRequest request){ return ApiResponse.ok(authService.refresh(request)); }
    /** 退出登录：撤销刷新令牌 */
    @PostMapping("/logout") public ApiResponse<Void> logout(@RequestBody(required = false) LogoutRequest request){ authService.logout(request); return ApiResponse.ok(null); }
}
