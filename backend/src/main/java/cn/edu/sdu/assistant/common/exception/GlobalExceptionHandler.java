package cn.edu.sdu.assistant.common.exception;

import cn.edu.sdu.assistant.common.model.ApiResponse;
import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import cn.edu.sdu.assistant.common.security.UnauthorizedException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(BusinessException.class) @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiResponse<Void> business(BusinessException e) { return ApiResponse.error(40001, e.getMessage()); }
    @ExceptionHandler(BindException.class) @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiResponse<Void> validation(BindException e) { return ApiResponse.error(40002, e.getAllErrors().getFirst().getDefaultMessage()); }
    @ExceptionHandler(UnauthorizedException.class) @ResponseStatus(HttpStatus.UNAUTHORIZED)
    public ApiResponse<Void> unauthorized(UnauthorizedException e) { return ApiResponse.error(40100, e.getMessage()); }

    /**
     * 请求体格式错误（如时间填成 "1"）：属于用户输入问题，返回 400 与可读提示，
     * 而不是落到通用异常变成“服务暂时不可用”。
     */
    @ExceptionHandler(HttpMessageNotReadableException.class) @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiResponse<Void> unreadable(HttpMessageNotReadableException e) {
        String message = "请求参数格式有误，请检查后重试";
        Throwable cause = e.getCause();
        if (cause instanceof InvalidFormatException invalid) {
            Class<?> target = invalid.getTargetType();
            if (LocalDateTime.class.equals(target)) {
                message = "时间格式无效，请填写完整日期和时间，例如 2026-12-01 10:00";
            } else if (LocalDate.class.equals(target)) {
                message = "日期格式无效，请填写完整日期，例如 2026-12-01";
            } else if (LocalTime.class.equals(target)) {
                message = "时间格式无效，请填写完整时间，例如 10:00";
            } else if (target != null && Number.class.isAssignableFrom(target)) {
                message = "数字格式有误，请填写有效数字";
            }
        } else if (cause instanceof com.fasterxml.jackson.databind.JsonMappingException mapping
                && mapping.getPath() != null && !mapping.getPath().isEmpty()) {
            message = "字段 " + mapping.getPath().getLast().getFieldName() + " 格式有误，请检查后重试";
        }
        log.warn("请求体解析失败：{}", e.getMessage());
        return ApiResponse.error(40002, message);
    }

    @ExceptionHandler(Exception.class) @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public ApiResponse<Void> unknown(Exception e) { log.error("未处理的服务异常", e); return ApiResponse.error(50000, "服务暂时不可用"); }
}

