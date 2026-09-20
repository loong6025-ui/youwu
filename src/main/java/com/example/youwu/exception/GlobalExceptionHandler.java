package com.example.youwu.exception;

import com.example.youwu.common.ErrorCode;
import com.example.youwu.common.Result;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.stream.Collectors;

/**
 * 全局异常处理。
 *
 * 三条纪律：
 *   1. 业务异常（BizException）原样透出 message —— 它是给用户看的
 *   2. 系统异常一律返回笼统提示，真实堆栈只进日志 —— 不把内部细节暴露给客户端
 *   3. 无论如何都返回 200 HTTP 状态 + 业务 code，前端只解析响应体
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(BizException.class)
    public Result<Void> handleBizException(BizException e, HttpServletRequest req) {
        // 业务异常是预期内的，用 warn 而非 error，避免污染错误告警
        log.warn("业务异常 [{}] {} -> {}: {}",
                req.getMethod(), req.getRequestURI(), e.getErrorCode().getCode(), e.getMessage());
        return Result.error(e.getErrorCode(), e.getMessage());
    }

    /** @Valid 校验失败（RequestBody） */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public Result<Void> handleValidation(MethodArgumentNotValidException e) {
        String detail = e.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage)
                .collect(Collectors.joining("；"));
        return Result.error(ErrorCode.BAD_REQUEST, detail.isEmpty() ? "参数校验失败" : detail);
    }

    /** @Valid 校验失败（表单绑定） */
    @ExceptionHandler(BindException.class)
    public Result<Void> handleBind(BindException e) {
        String detail = e.getFieldErrors().stream()
                .map(FieldError::getDefaultMessage)
                .collect(Collectors.joining("；"));
        return Result.error(ErrorCode.BAD_REQUEST, detail.isEmpty() ? "参数校验失败" : detail);
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public Result<Void> handleMissingParam(MissingServletRequestParameterException e) {
        return Result.error(ErrorCode.BAD_REQUEST, "缺少必要参数：" + e.getParameterName());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public Result<Void> handleUnreadable(HttpMessageNotReadableException e) {
        return Result.error(ErrorCode.BAD_REQUEST, "请求体格式错误");
    }

    /**
     * 兜底。
     * 注意：这里不把 e.getMessage() 返回给客户端 —— 它可能包含 SQL 片段、
     * 文件路径等内部信息。真实原因只写日志。
     */
    @ExceptionHandler(Exception.class)
    public Result<Void> handleUnexpected(Exception e, HttpServletRequest req) {
        log.error("未预期的异常 [{}] {}", req.getMethod(), req.getRequestURI(), e);
        return Result.error(ErrorCode.INTERNAL_ERROR);
    }
}
