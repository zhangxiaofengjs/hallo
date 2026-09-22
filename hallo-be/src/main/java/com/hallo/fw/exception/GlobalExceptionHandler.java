package com.hallo.fw.exception;

import java.util.stream.Collectors;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.BindException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.hallo.api.common.dto.response.HttpResponse;

import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;

/**
 * 全局异常处理器：兜底未被 {@code @SafeResponse} 切面吞掉的 Controller 异常并写日志。
 *
 * <p>
 * 优先级低于 {@link WebhookExceptionHandler}（其 {@code HIGHEST_PRECEDENCE}），
 * 避免 webhook 专用异常被本类 {@code Exception.class} 收成通用错误响应。
 *
 * <p>
 * 注意：WebSocket（{@code ChatController}）不走本处理器，由 {@link com.hallo.fw.exception.WsExceptionHandler}
 * 捕获记日志。
 * 过滤器链里的未登录（{@code AuthenticationEntryPoint}）也不经本类。
 */
@RestControllerAdvice
@Order(Ordered.LOWEST_PRECEDENCE)
@Slf4j
public class GlobalExceptionHandler {

  /** 预期内业务失败：记 warn，把文案返回前端 */
  @ExceptionHandler(BizException.class)
  public HttpResponse handleBizException(BizException ex) {
    log.warn("业务异常：{}", ex.getMessage());
    return HttpResponse.error(ex.getMessage());
  }

  /** @RequestBody + @Valid 校验失败 */
  @ExceptionHandler(MethodArgumentNotValidException.class)
  public HttpResponse handleMethodArgumentNotValid(MethodArgumentNotValidException ex) {
    String message = ex.getBindingResult().getFieldErrors().stream()
        .map(err -> err.getField() + " " + err.getDefaultMessage())
        .collect(Collectors.joining("；"));
    if (message.isBlank()) {
      message = "参数校验失败";
    }
    log.warn("参数校验失败：{}", message);
    return HttpResponse.error(message);
  }

  /** 表单 / 查询参数绑定校验失败 */
  @ExceptionHandler(BindException.class)
  public HttpResponse handleBindException(BindException ex) {
    String message = ex.getBindingResult().getFieldErrors().stream()
        .map(err -> err.getField() + " " + err.getDefaultMessage())
        .collect(Collectors.joining("；"));
    if (message.isBlank()) {
      message = "参数校验失败";
    }
    log.warn("参数绑定失败：{}", message);
    return HttpResponse.error(message);
  }

  /** 方法级约束（如 @RequestParam @NotBlank）校验失败 */
  @ExceptionHandler(ConstraintViolationException.class)
  public HttpResponse handleConstraintViolation(ConstraintViolationException ex) {
    String message = ex.getConstraintViolations().stream()
        .map(v -> v.getPropertyPath() + " " + v.getMessage())
        .collect(Collectors.joining("；"));
    if (message.isBlank()) {
      message = "参数校验失败";
    }
    log.warn("约束校验失败：{}", message);
    return HttpResponse.error(message);
  }

  /** 请求体 JSON 无法解析 */
  @ExceptionHandler(HttpMessageNotReadableException.class)
  public HttpResponse handleHttpMessageNotReadable(HttpMessageNotReadableException ex) {
    log.warn("请求体格式错误：{}", ex.getMostSpecificCause().getMessage());
    return HttpResponse.error("请求体格式错误");
  }

  /** 已登录但无权限（若冒泡到 Controller 层） */
  @ExceptionHandler(AccessDeniedException.class)
  public HttpResponse handleAccessDenied(AccessDeniedException ex) {
    log.warn("访问被拒绝：{}", ex.getMessage());
    return HttpResponse.error("没有权限执行此操作");
  }

  /** 认证失败（多数情况由 Security EntryPoint 处理；此处作兜底） */
  @ExceptionHandler(AuthenticationException.class)
  public HttpResponse handleAuthentication(AuthenticationException ex) {
    log.warn("认证失败：{}", ex.getMessage());
    return HttpResponse.error("未授权的访问");
  }

  /** 未预期系统错误：记 error + 堆栈，前端只给通用提示 */
  @ExceptionHandler(Exception.class)
  public HttpResponse handleException(Exception ex) {
    log.error("系统异常", ex);
    return HttpResponse.error("系统异常，请联系管理员");
  }
}
