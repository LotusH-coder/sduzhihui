package cn.edu.sdu.assistant.knowledge.controller;

import cn.edu.sdu.assistant.common.model.ApiResponse;
import cn.edu.sdu.assistant.knowledge.dto.KnowledgeAskRequest;
import cn.edu.sdu.assistant.knowledge.dto.KnowledgeAskResult;
import cn.edu.sdu.assistant.knowledge.dto.KnowledgeDocumentView;
import cn.edu.sdu.assistant.knowledge.dto.KnowledgeNoteRequest;
import cn.edu.sdu.assistant.knowledge.dto.KnowledgeUpdateRequest;
import cn.edu.sdu.assistant.knowledge.dto.SharedKnowledgeView;
import cn.edu.sdu.assistant.knowledge.service.KnowledgeService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Map;

@RestController
@RequestMapping("/knowledge")
@RequiredArgsConstructor
public class KnowledgeController {
    private final KnowledgeService service;

    @GetMapping("/capabilities")
    public ApiResponse<Map<String, Object>> capabilities() {
        return ApiResponse.ok(service.capabilities());
    }

    @GetMapping("/export")
    public ResponseEntity<byte[]> export(@RequestParam(required = false) String query,
                                         @RequestParam(required = false) Long courseId,
                                         @RequestParam(required = false) String semester,
                                         @RequestParam(required = false) String docType,
                                         @RequestParam(required = false) String indexStatus) {
        byte[] data = service.exportExcel(query, courseId, semester, docType, indexStatus);
        String asciiName = "knowledge-" + LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE) + ".xlsx";
        String utf8Name = URLEncoder.encode("知识库资料-" + LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE) + ".xlsx",
                StandardCharsets.UTF_8).replace("+", "%20");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + asciiName + "\"; filename*=UTF-8''" + utf8Name)
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(data);
    }

    @GetMapping("/documents")
    public ApiResponse<Map<String, Object>> list(@RequestParam(required = false) String query,
                                                 @RequestParam(required = false) Long courseId,
                                                 @RequestParam(required = false) String semester,
                                                 @RequestParam(required = false) String docType,
                                                 @RequestParam(required = false) String indexStatus,
                                                 @RequestParam(defaultValue = "1") int page,
                                                 @RequestParam(defaultValue = "10") int size) {
        return ApiResponse.ok(service.list(query, courseId, semester, docType, indexStatus, page, size));
    }

    @GetMapping("/documents/{id}")
    public ApiResponse<KnowledgeDocumentView> detail(@PathVariable Long id) {
        return ApiResponse.ok(service.detail(id));
    }

    @PostMapping("/upload")
    public ApiResponse<KnowledgeDocumentView> upload(@RequestPart("file") MultipartFile file,
                                                     @RequestParam(required = false) Long courseId,
                                                     @RequestParam(required = false) String semester,
                                                     @RequestParam(required = false) String projectName,
                                                     @RequestParam(required = false) String keywords,
                                                     @RequestParam(required = false) String summary,
                                                     @RequestParam(required = false) String title) {
        return ApiResponse.ok(service.upload(file, courseId, semester, projectName, keywords, summary, title));
    }

    @PostMapping("/note")
    public ApiResponse<KnowledgeDocumentView> createNote(@Valid @RequestBody KnowledgeNoteRequest request) {
        return ApiResponse.ok(service.createNote(request));
    }

    @PutMapping("/documents/{id}")
    public ApiResponse<KnowledgeDocumentView> update(@PathVariable Long id,
                                                     @Valid @RequestBody KnowledgeUpdateRequest request) {
        return ApiResponse.ok(service.update(id, request));
    }

    @DeleteMapping("/documents/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ApiResponse.ok(null);
    }

    @PostMapping("/documents/{id}/reindex")
    public ApiResponse<KnowledgeDocumentView> reindex(@PathVariable Long id) {
        return ApiResponse.ok(service.reindex(id));
    }

    /** 生成或返回当前有效的分享码（重复调用幂等） */
    @PostMapping("/documents/{id}/share")
    public ApiResponse<Map<String, Object>> share(@PathVariable Long id) {
        return ApiResponse.ok(service.share(id));
    }

    /** 撤销分享码；未分享或已撤销时幂等返回 */
    @DeleteMapping("/documents/{id}/share")
    public ApiResponse<Void> revokeShare(@PathVariable Long id) {
        service.revokeShare(id);
        return ApiResponse.ok(null);
    }

    /** 凭分享码查看资料摘要（免登录，白名单放行） */
    @GetMapping("/shared/{code}")
    public ApiResponse<SharedKnowledgeView> sharedView(@PathVariable String code) {
        return ApiResponse.ok(service.sharedView(code));
    }

    @PostMapping("/ask")
    public ApiResponse<KnowledgeAskResult> ask(@Valid @RequestBody KnowledgeAskRequest request) {
        return ApiResponse.ok(service.ask(request.question()));
    }
}
