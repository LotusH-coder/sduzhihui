package cn.edu.sdu.assistant.file.controller;

import cn.edu.sdu.assistant.common.model.ApiResponse;
import cn.edu.sdu.assistant.file.entity.FileAttachment;
import cn.edu.sdu.assistant.file.service.LocalFileService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/files")
@RequiredArgsConstructor
public class FileController {
    private final LocalFileService service;

    @PostMapping("/upload")
    public ApiResponse<FileAttachment> upload(@RequestPart("file") MultipartFile file,
                                              @RequestParam(required = false) String businessType,
                                              @RequestParam(required = false) Long businessId) {
        return ApiResponse.ok(service.save(file, businessType, businessId));
    }

    @GetMapping("/{id}/download")
    public ResponseEntity<Resource> download(@PathVariable Long id) {
        FileAttachment a = service.requireAccessible(id);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION, attachmentDisposition(a))
                .body(service.resource(a));
    }

    /** 在线预览：以 inline 方式返回文件流，浏览器可直接展示图片/PDF/文本等，其他类型由浏览器自行处理 */
    @GetMapping("/{id}/preview")
    public ResponseEntity<Resource> preview(@PathVariable Long id) {
        FileAttachment a = service.requireAccessible(id);
        return ResponseEntity.ok()
                .contentType(previewMediaType(a))
                .header(HttpHeaders.CONTENT_DISPOSITION, inlineDisposition(a))
                .body(service.resource(a));
    }

    /**
     * 下载文件名：ASCII 兜底名 + filename*=UTF-8''，与导出 Excel 的写法保持一致。
     * 不再使用 ContentDisposition.filename()，它会生成 RFC 2047 的 filename="=?UTF-8?Q?...?="，
     * 前端按 filename*= 解析时会先匹配到这一段，导致中文文件名显示成 =E8=BD=AF... 的乱码。
     */
    private String attachmentDisposition(FileAttachment a) {
        String original = a.getOriginalName() == null ? "file" : a.getOriginalName();
        return "attachment; filename=\"" + asciiFallback(original, a.getId()) + "\"; filename*=UTF-8''" + encodeName(original);
    }

    private String inlineDisposition(FileAttachment a) {
        String original = a.getOriginalName() == null ? "file" : a.getOriginalName();
        return "inline; filename=\"" + asciiFallback(original, a.getId()) + "\"; filename*=UTF-8''" + encodeName(original);
    }

    /** 纯 ASCII 兜底名：非 ASCII 字符替换为下划线，保证老客户端也能拿到可用的文件名 */
    private String asciiFallback(String original, Long id) {
        String ext = "";
        int dot = original.lastIndexOf('.');
        if (dot > 0 && dot < original.length() - 1) ext = original.substring(dot);
        String base = dot > 0 ? original.substring(0, dot) : original;
        // 保留其中的 ASCII 片段（如 "assessment-20260101"），中文部分压成下划线后收尾合并
        String asciiBase = base.replaceAll("[^\\x20-\\x7E]", "_").replaceAll("[\"\\\\]", "_")
                .replaceAll("_+", "_").replaceAll("^_|_$", "").trim();
        if (asciiBase.isBlank()) asciiBase = "file-" + id;
        return asciiBase + ext.replaceAll("[^\\x20-\\x7E]", "_");
    }

    private String encodeName(String original) {
        return URLEncoder.encode(original, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private MediaType previewMediaType(FileAttachment a) {
        try {
            return MediaType.parseMediaType(a.getMimeType() == null || a.getMimeType().isBlank()
                    ? "application/octet-stream" : a.getMimeType());
        } catch (Exception e) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
    }
}
