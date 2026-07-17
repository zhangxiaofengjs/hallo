package com.hallo.fw.util;

import com.github.houbb.pinyin.util.PinyinHelper;
import com.github.houbb.pinyin.constant.enums.PinyinStyleEnum;

/**
 * 拼音工具类：为昵称生成首字母分组标识和排序键
 *
 * <p>分组规则：
 * <ul>
 *   <li>中文：取拼音首字母大写（张三 → Z）</li>
 *   <li>英文：取首字母大写（Alice → A）</li>
 *   <li>平假名(U+3040-309F)/片假名(U+30A0-30FF)：保留首个假名（あおい → あ）</li>
 *   <li>数字/符号/其他：返回 #</li>
 * </ul>
 *
 * <p>排序键规则：
 * <ul>
 *   <li>中文：全拼小写无空格（张三 → zhangsan）</li>
 *   <li>英文：小写原文</li>
 *   <li>假名：原文保留</li>
 *   <li>其他：原文</li>
 * </ul>
 */
public class FWPinyinUtil {

  /** c_nickname_key 列长度限制，超出部分截断 */
  private static final int NICKNAME_KEY_MAX_LENGTH = 120;

  private FWPinyinUtil() {}

  /**
   * 计算昵称的首字母分组标识
   */
  public static String getNicknameInitial(String nickname) {
    if (nickname == null || nickname.trim().isEmpty()) {
      return "#";
    }
    String trimmed = nickname.trim();
    char firstChar = trimmed.charAt(0);

    // 平假名范围 U+3040-309F
    if (firstChar >= '぀' && firstChar <= 'ゟ') {
      return String.valueOf(firstChar);
    }

    // 片假名范围 U+30A0-30FF → 转为平假名
    if (firstChar >= '゠' && firstChar <= 'ヿ') {
      return String.valueOf((char) (firstChar - 0x60));
    }

    // CJK统一汉字范围 U+4E00-9FFF
    if (firstChar >= '一' && firstChar <= '鿿') {
      String pinyin = PinyinHelper.toPinyin(trimmed, PinyinStyleEnum.NORMAL);
      if (pinyin != null && !pinyin.isEmpty()) {
        String first = pinyin.trim().substring(0, 1).toUpperCase();
        if (first.charAt(0) >= 'A' && first.charAt(0) <= 'Z') {
          return first;
        }
      }
    }

    // 英文字母
    if ((firstChar >= 'A' && firstChar <= 'Z') || (firstChar >= 'a' && firstChar <= 'z')) {
      return String.valueOf(Character.toUpperCase(firstChar));
    }

    // 其他
    return "#";
  }

  /**
   * 计算昵称的排序键（全拼，无声调，小写，去空格）
   */
  public static String getNicknameKey(String nickname) {
    if (nickname == null || nickname.trim().isEmpty()) {
      return nickname;
    }
    String trimmed = nickname.trim();
    char firstChar = trimmed.charAt(0);

    String result;

    // 假名保留原文
    if ((firstChar >= '぀' && firstChar <= 'ゟ')
        || (firstChar >= '゠' && firstChar <= 'ヿ')) {
      result = trimmed;
    } else if (firstChar >= '一' && firstChar <= '鿿') {
      // 中文转拼音（NORMAL 风格：无声调）
      String pinyin = PinyinHelper.toPinyin(trimmed, PinyinStyleEnum.NORMAL, "");
      if (pinyin != null && !pinyin.isEmpty()) {
        result = pinyin.toLowerCase();
      } else {
        result = trimmed;
      }
    } else if ((firstChar >= 'A' && firstChar <= 'Z') || (firstChar >= 'a' && firstChar <= 'z')) {
      // 英文小写
      result = trimmed.toLowerCase();
    } else {
      // 其他保留原文
      result = trimmed;
    }

    // 截断至列长度限制，避免插入报错
    if (result.length() > NICKNAME_KEY_MAX_LENGTH) {
      return result.substring(0, NICKNAME_KEY_MAX_LENGTH);
    }
    return result;
  }
}
