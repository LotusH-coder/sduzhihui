package cn.edu.sdu.assistant.common.exception;

import cn.edu.sdu.assistant.common.model.ApiResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.validation.BindException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import cn.edu.sdu.assistant.common.security.UnauthorizedException;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(BusinessException.class) @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiResponse<Void> business(BusinessException e) { return ApiResponse.error(40001, e.getMessage()); }
    @ExceptionHandler(BindException.class) @ResponseStatus(HttpStatus.BAD_REQUEST)
    public ApiResponse<Void> validation(BindException e) { return ApiResponse.error(40002, e.getAllErrors().getFirst().getDefaultMessage()); }
    @ExceptionHandler(UnauthorizedException.class) @ResponseStatus(HttpStatus.UNAUTHORIZED)
    public ApiResponse<Void> unauthorized(UnauthorizedException e) { return ApiResponse.error(40100, e.getMessage()); }
    @ExceptionHandler(Exception.class) @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public ApiResponse<Void> unknown(Exception e) { log.error("未处理的服务异常", e); return ApiResponse.error(50000, "服务暂时不可用"); }
}

