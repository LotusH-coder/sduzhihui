package cn.edu.sdu.assistant.information.controller;

import cn.edu.sdu.assistant.common.model.ApiResponse;
import cn.edu.sdu.assistant.information.dto.*;
import cn.edu.sdu.assistant.information.entity.InformationSource;
import cn.edu.sdu.assistant.information.service.InformationFetchService;
import cn.edu.sdu.assistant.information.service.InformationService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/information")
@RequiredArgsConstructor
public class InformationController {
    private final InformationService service;
    private final InformationFetchService fetchService;

    @GetMapping
    public ApiResponse<PageView<InformationView>> list(@RequestParam(required = false) String query,
                                                       @RequestParam(required = false) String status,
                                                       @RequestParam(required = false) String category,
                                                       @RequestParam(required = false) Boolean onlyUnread,
                                                       @RequestParam(defaultValue = "1") long page,
                                                       @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(service.list(query, status, category, onlyUnread, page, size));
    }

    @GetMapping("/stats")
    public ApiResponse<Map<String, Object>> stats() {
        return ApiResponse.ok(service.stats());
    }

    @GetMapping("/ai-status")
    public ApiResponse<Map<String, Object>> aiStatus() {
        return ApiResponse.ok(Map.of("message", service.aiStatus()));
    }

    @GetMapping("/sources")
    public ApiResponse<List<InformationSource>> sources() {
        return ApiResponse.ok(service.sources());
    }

    @GetMapping("/{id}")
    public ApiResponse<InformationView> detail(@PathVariable Long id,
                                               @RequestParam(defaultValue = "true") boolean markRead) {
        return ApiResponse.ok(service.detail(id, markRead));
    }

    @PostMapping
    public ApiResponse<InformationView> create(@RequestBody InformationCreateRequest request) {
        return ApiResponse.ok(service.createFromText(request));
    }

    @PostMapping("/upload")
    public ApiResponse<InformationView> upload(@RequestPart("file") MultipartFile file) {
        return ApiResponse.ok(service.createFromUpload(file));
    }

    @PutMapping("/{id}")
    public ApiResponse<InformationView> update(@PathVariable Long id, @RequestBody InformationUpdateRequest request) {
        return ApiResponse.ok(service.update(id, request));
    }

    @PutMapping("/{id}/status")
    public ApiResponse<InformationView> status(@PathVariable Long id, @RequestBody Map<String, String> body) {
        return ApiResponse.ok(service.updateStatus(id, body.get("status")));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ApiResponse.ok(null);
    }

    @PostMapping("/{id}/convert")
    public ApiResponse<Map<String, Object>> convert(@PathVariable Long id, @RequestBody ConvertRequest request) {
        return ApiResponse.ok(service.convert(id, request.target()));
    }

    @PostMapping("/{id}/tags")
    public ApiResponse<Void> addTag(@PathVariable Long id, @RequestBody TagRequest request) {
        service.addTag(id, request.name());
        return ApiResponse.ok(null);
    }

    @DeleteMapping("/{id}/tags/{name}")
    public ApiResponse<Void> removeTag(@PathVariable Long id, @PathVariable String name) {
        service.removeTag(id, name);
        return ApiResponse.ok(null);
    }

    @PostMapping("/sources")
    public ApiResponse<InformationSource> addSource(@RequestBody SourceRequest request) {
        return ApiResponse.ok(service.addSource(request));
    }

    @PutMapping("/sources/{id}/enabled")
    public ApiResponse<InformationSource> enabled(@PathVariable Long id, @RequestBody Map<String, Boolean> body) {
        return ApiResponse.ok(service.setSourceEnabled(id, Boolean.TRUE.equals(body.get("enabled"))));
    }

    @PostMapping("/sources/{id}/fetch")
    public ApiResponse<Map<String, Object>> fetch(@PathVariable Long id) {
        return ApiResponse.ok(fetchService.fetch(id));
    }
}
