package cn.edu.sdu.assistant.ai.controller;
import cn.edu.sdu.assistant.common.model.ApiResponse; import org.springframework.beans.factory.annotation.Value; import org.springframework.web.bind.annotation.*; import java.util.Map;
@RestController @RequestMapping("/ai") public class AiController { @Value("${app.ai.api-key:}") private String apiKey; @GetMapping("/status") public ApiResponse<Map<String,Object>> status(){return ApiResponse.ok(Map.of("configured",!apiKey.isBlank(),"message",apiKey.isBlank()?"AI 服务尚未配置":"AI 服务已配置"));} }

