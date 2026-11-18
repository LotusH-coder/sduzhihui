package cn.edu.sdu.assistant.ai.controller;

import cn.edu.sdu.assistant.ai.dto.AiChatResult;
import cn.edu.sdu.assistant.ai.service.AiChatClient;
import cn.edu.sdu.assistant.ai.service.AiChatService;
import cn.edu.sdu.assistant.ai.service.AiQueryService;
import cn.edu.sdu.assistant.common.model.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/ai")
@RequiredArgsConstructor
public class AiController {

    private final AiQueryService queryService;
    private final AiChatClient ai;
    private final AiChatService chatService;

    /** AI 配置状态（免登录）：只返回是否可用、服务商与模型名，不含密钥 */
    @GetMapping("/status")
    public ApiResponse<Map<String, Object>> status() {
        Map<String, Object> out = new LinkedHashMap<>();
        boolean configured = ai.configured();
        out.put("configured", configured);
        out.put("provider", ai.provider());
        out.put("model", ai.model());
        out.put("message", configured
                ? ai.provider() + " 已配置，模型 " + ai.model()
                : "AI 服务尚未配置：请在 backend/.env 设置 AI_API_KEY");
        return ApiResponse.ok(out);
    }

    /** 连通性测试（需登录）：发起一次最小对话，验证密钥与模型是否可用 */
    @PostMapping("/test")
    public ApiResponse<Map<String, Object>> test() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("provider", ai.provider());
        out.put("model", ai.model());
        long startedAt = System.currentTimeMillis();
        var reply = ai.chat("你是连通性测试助手。", "只回复两个字：正常", 32);
        out.put("latencyMs", System.currentTimeMillis() - startedAt);
        out.put("ok", reply.isPresent());
        out.put("reply", reply.orElse(null));
        out.put("message", reply.isPresent()
                ? "模型调用正常"
                : (ai.configured() ? "调用失败，请检查密钥、余额与网络" : "尚未配置 AI_API_KEY"));
        out.put("checkedAt", LocalDateTime.now());
        return ApiResponse.ok(out);
    }

    /** 智能问答（需登录）：先检索本人知识库与相关业务数据，再让模型仅依据片段回答；始终返回来源 */
    @PostMapping("/chat")
    public ApiResponse<AiChatResult> chat(@RequestBody(required = false) AiChatRequest request) {
        return ApiResponse.ok(chatService.chat(request == null ? null : request.question()));
    }

    /** 只读查询工具清单（需登录） */
    @GetMapping("/tools")
    public ApiResponse<List<Map<String, Object>>> tools() {
        return ApiResponse.ok(queryService.tools());
    }

    /** 执行只读查询：结果为本人数据实时检索，带来源，不做模型生成 */
    @PostMapping("/tools/{code}/invoke")
    public ApiResponse<Map<String, Object>> invoke(@PathVariable String code,
                                                   @RequestBody(required = false) AiQueryRequest request) {
        return ApiResponse.ok(queryService.invoke(code, request == null ? null : request.keyword()));
    }
}
