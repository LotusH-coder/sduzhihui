package cn.edu.sdu.assistant.importer.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Windows OCR 识别结果：保留词级坐标，供「按列还原表格」使用。
 * 对应 windows-ocr.ps1 输出的 JSON。
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record OcrLayout(int width, int height, List<Line> lines) {

    /** 一行识别文本及其中的词（词带坐标，坐标单位为图片像素）。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Line(String text, List<Word> words) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Word(String text, double x, double y, double w, double h) {
        public double centerX() { return x + w / 2; }
        public double centerY() { return y + h / 2; }
    }

    /** 按行拼接的纯文本，兼容只做文字提取的调用方。 */
    public String text() {
        if (lines == null) return "";
        return lines.stream()
                .map(Line::text)
                .filter(text -> text != null && !text.isBlank())
                .collect(Collectors.joining("\n"));
    }
}
