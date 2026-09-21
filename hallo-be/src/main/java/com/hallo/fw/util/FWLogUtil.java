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
    StringWriter sw = new StringWriter();
    PrintWriter pw = new PrintWriter(sw);
    e.printStackTrace(pw);

    pw.flush();
    sw.flush();

    String err = sw.toString();
    FWLogUtil.error(err);
  }

  public static void error(String err, Object... params) {
    String message = String.format(err, params);
    System.out.println("error:" + message);
    log.error(message);
  }

  public static void warn(String wrn, Object... params) {
    String message = String.format(wrn, params);
    System.out.println("warn:" + message);
    log.warn(message);
  }

  public static void info(String info) {
    System.out.println("info:" + info);
    log.info(info);
  }
}
