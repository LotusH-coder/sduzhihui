package cn.edu.sdu.assistant.common.config;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import org.springframework.boot.jackson.JsonComponent;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

/**
 * 统一 LocalDateTime 反序列化：前端 datetime-local 输入框产出空格分隔时间
 * （2026-12-25 10:00:00），Jackson 默认只认 ISO 的 T 分隔，导致日程/实验等接口 500。
 * 这里两种格式都兼容。用 @JsonComponent 注册，Spring Boot 会自动覆盖默认反序列化器。
 */
@JsonComponent
public class JacksonConfig extends JsonDeserializer<LocalDateTime> {

    private static final DateTimeFormatter SPACE_DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter SPACE_DATE_TIME_MINUTE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    @Override
    public LocalDateTime deserialize(JsonParser p, DeserializationContext ctx) throws IOException {
        String value = p.getValueAsString();
        if (value == null || value.isBlank()) return null;
        value = value.trim();
        try {
            // 标准 ISO：yyyy-MM-ddTHH:mm:ss[.SSS]
            return LocalDateTime.parse(value);
        } catch (DateTimeParseException ignored) {
            try {
                // 兼容空格分隔（前端 datetime-local 输出）
                return LocalDateTime.parse(value, SPACE_DATE_TIME);
            } catch (DateTimeParseException ignored2) {
                try {
                    return LocalDateTime.parse(value, SPACE_DATE_TIME_MINUTE);
                } catch (DateTimeParseException ignored3) {
                    // 纯日期按当天 00:00 处理
                    try {
                        return LocalDate.parse(value).atStartOfDay();
                    } catch (DateTimeParseException fatal) {
                        throw ctx.weirdStringException(value, LocalDateTime.class,
                                "时间格式无效，应为 yyyy-MM-dd HH:mm:ss 或 ISO 格式");
                    }
                }
            }
        }
    }
}
