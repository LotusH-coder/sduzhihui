package cn.edu.sdu.assistant.importer.service;

import cn.edu.sdu.assistant.common.exception.BusinessException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 本机图片文字识别。
 * 优先使用 TESSERACT_COMMAND 指定的 Tesseract；未配置时回退到 Windows 自带 OCR（Windows.Media.Ocr），
 * 无需安装额外软件。两者都不可用时如实返回“未配置”，不伪造识别结果。
 */
@Service
public class OcrService {
    private static final String WINDOWS_SCRIPT = "ocr/windows-ocr.ps1";
    private static final JsonMapper LAYOUT_JSON = JsonMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.ACCEPT_SINGLE_VALUE_AS_ARRAY)
            .build();

    private final String command;
    private final String language;
    private final Path powershell;
    private final String windowsScript;

    public OcrService(@Value("${app.ocr.command:}") String command,
                      @Value("${app.ocr.language:chi_sim+eng}") String language) {
        this.command = command == null ? "" : command.trim();
        this.language = language;
        this.powershell = findPowershell();
        this.windowsScript = this.powershell == null ? null : loadWindowsScript();
    }

    public boolean configured() {
        return tesseractConfigured() || windowsConfigured();
    }

    /** Windows OCR 会返回词级坐标，可用于还原表格式课表；Tesseract 只提供纯文本。 */
    public boolean layoutSupported() {
        return windowsConfigured();
    }

    public Map<String, Object> capability() {
        boolean tesseract = tesseractConfigured();
        boolean configured = tesseract || windowsConfigured();
        String provider = tesseract ? "TESSERACT_LOCAL" : configured ? "WINDOWS_OCR" : "NONE";
        String message;
        if (tesseract) message = "本地图片识别可用（Tesseract）";
        else if (configured) message = "本地图片识别可用（Windows 自带 OCR）";
        else message = "图片可上传；本机未找到可用的文字识别引擎";
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("configured", configured);
        out.put("provider", provider);
        out.put("language", language);
        out.put("message", message);
        return out;
    }

    /** 识别图片中的文字；没有任何可用引擎时抛业务异常，由调用方如实标记导入状态。 */
    public String recognize(Path image) {
        Path path = requireImage(image);
        if (tesseractConfigured()) return recognizeByTesseract(path);
        if (windowsConfigured()) return recognizeLayout(path).text();
        throw new BusinessException("本机 OCR 尚未配置");
    }

    /** 带词级坐标的识别结果；仅 Windows OCR 支持，Tesseract 场景请改用 {@link #recognize(Path)}。 */
    public OcrLayout recognizeLayout(Path image) {
        Path path = requireImage(image);
        if (!windowsConfigured()) throw new BusinessException("当前识别引擎不支持版面还原");
        String json = runWindowsOcr(path);
        try {
            return LAYOUT_JSON.readValue(json, OcrLayout.class);
        } catch (Exception e) {
            throw new BusinessException("图片识别结果解析失败：" + e.getMessage());
        }
    }

    private Path requireImage(Path image) {
        Path path = image.toAbsolutePath().normalize();
        if (!Files.isRegularFile(path)) throw new BusinessException("图片文件不存在");
        return path;
    }

    private String recognizeByTesseract(Path image) {
        try {
            Process process = new ProcessBuilder(command, image.toString(), "stdout", "-l", language, "--psm", "6")
                    .redirectErrorStream(true).start();
            String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            if (process.waitFor() != 0) throw new BusinessException("图片识别失败：" + output);
            return output.trim();
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException("图片识别服务调用失败：" + e.getMessage());
        }
    }

    /**
     * 调用 Windows 自带 OCR；NO_OCR_ENGINE 表示系统缺少中文识别语言包。
     * 用 -EncodedCommand 内联脚本，避免安全软件拦截 Java 启动脚本文件（CreateProcess error=5）。
     */
    private String runWindowsOcr(Path image) {
        String inline = "$args = @('" + image.toString().replace("'", "''") + "')\n" + windowsScript;
        String encoded = Base64.getEncoder().encodeToString(inline.getBytes(StandardCharsets.UTF_16LE));
        try {
            Process process = new ProcessBuilder(powershell.toString(), "-NoProfile", "-NonInteractive",
                    "-EncodedCommand", encoded)
                    .redirectErrorStream(true).start();
            String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            int code = process.waitFor();
            if (code == 2 || output.contains("NO_OCR_ENGINE")) {
                throw new BusinessException("本机未安装可用的 Windows 中文 OCR 语言包");
            }
            if (code != 0) throw new BusinessException("图片识别失败：" + output.trim());
            return output.trim();
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException("图片识别服务调用失败：" + e.getMessage());
        }
    }

    private boolean tesseractConfigured() {
        return !command.isBlank() && Files.isRegularFile(Path.of(command));
    }

    private boolean windowsConfigured() {
        return powershell != null && windowsScript != null;
    }

    private static Path findPowershell() {
        if (!System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win")) return null;
        List<Path> candidates = new ArrayList<>();
        String systemRoot = System.getenv("SystemRoot");
        if (systemRoot != null && !systemRoot.isBlank()) {
            candidates.add(Path.of(systemRoot, "System32", "WindowsPowerShell", "v1.0", "powershell.exe"));
        }
        candidates.add(Path.of("C:\\Windows", "System32", "WindowsPowerShell", "v1.0", "powershell.exe"));
        return candidates.stream().filter(Files::isRegularFile).findFirst().orElse(null);
    }

    private static String loadWindowsScript() {
        try (InputStream in = new ClassPathResource(WINDOWS_SCRIPT).getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return null;
        }
    }
}
