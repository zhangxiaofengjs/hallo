package com.hallo.fw.util;

import java.io.PrintWriter;
import java.io.StringWriter;

import lombok.extern.slf4j.Slf4j;

/**
 * @author zhangxiaofeng@hyron.com
 * @date 2023/07/06
 */
@Slf4j
public class FWLogUtil {
  public static void error(Exception e) {
    error((Throwable) e);
  }

  public static void error(Throwable t) {
    StringWriter sw = new StringWriter();
    PrintWriter pw = new PrintWriter(sw);
    t.printStackTrace(pw);
    pw.flush();
    sw.flush();
    error(sw.toString());
  }

  public static void error(String err, Object... params) {
    String message = String.format(err, params);
    System.out.println("error:" + message);
    log.error(message);
  }

  /** 带堆栈的 error：先打摘要，再打完整堆栈 */
  public static void error(String message, Throwable t) {
    System.err.println("error:" + message);
    log.error(message, t);
  }

  public static void warn(String wrn, Object... params) {
    Object[] formatArgs = params;
    Throwable cause = null;
    // 末尾若是 Throwable，不参与 String.format，单独附带堆栈
    if (params != null && params.length > 0 && params[params.length - 1] instanceof Throwable) {
      cause = (Throwable) params[params.length - 1];
      formatArgs = new Object[params.length - 1];
      System.arraycopy(params, 0, formatArgs, 0, params.length - 1);
    }
    String message = formatArgs.length == 0 ? wrn : String.format(wrn, formatArgs);
    System.out.println("warn:" + message);
    if (cause != null) {
      log.warn(message, cause);
    } else {
      log.warn(message);
    }
  }

  public static void info(String info) {
    System.out.println("info:" + info);
    log.info(info);
  }
}
