package com.hallo.fw.util;

import java.util.regex.Pattern;

import com.hallo.fw.exception.BizException;


/**
 * @author zhangxiaofeng@hyron.com
 * @date 2023/07/06
 */
public class FWString {
	/**
	 * 正则表达式：验证邮箱
	 */
	public static final String REGEX_EMAIL = "^([a-z0-9A-Z]+[-|\\.]?)+[a-z0-9A-Z]?@([a-z0-9A-Z]+(-[a-z0-9A-Z]+)?\\.)+[a-zA-Z]{2,}$";

	public static boolean isNullOrEmpty(String str) {
		return str == null || "".equals(str);
	}

	public static boolean equals(String str1, String str2) {
		if (str1 == null && str2 == null)
			return true;

		if (str1 != null)
			return str1.equals(str2);

		return str2.equals(str1);
	}

	public static String trim(String str, String trim) {
		if (isNullOrEmpty(str)) {
			return str;
		}

		if (str.startsWith(trim)) {
			str = str.substring(trim.length());
		}

		if (str.endsWith(trim)) {
			str = str.substring(0, str.length() - trim.length());
		}

		return str;
	}

	public static int len(String str) {
		if (str == null) {
			return 0;
		}
		return str.length();
	}


	public static boolean isEmail(String email) {
		return Pattern.matches(REGEX_EMAIL, email);
	}

	public static Double parseDouble(String str) {
		try {
			double value = Double.parseDouble(str);
			return value;
		} catch (Exception e) {
			return null;
		}
	}

	public static Integer parseInteger(String str) {
		try {
			int value = Integer.parseInt(str);
			return value;
		} catch (Exception e) {
			return null;
		}
	}

	/**
	 * 省略指定长度后面的字符
	 * 
	 * @param str
	 * @param limit
	 * @return
	 */
	public static String omit(String str, int limit) {
		if (isNullOrEmpty(str)) {
			return "";
		}

		if (str.length() > limit) {
			return str.substring(0, limit) + "...";
		}
		return str;
	}

	/**
	 * 去除字符串开头和结尾的所有半角、全角空格
	 */
	public static String trimHalfFullWidthSpace(String str) {
		if (isNullOrEmpty(str)) {
			return str;
		}
		String strTrimBefore = str;
		String strTrimAfter = str;
		do {
			strTrimBefore = strTrimAfter;
			strTrimAfter = trim(strTrimBefore, " ");// 半角空格
			strTrimAfter = trim(strTrimAfter, "　");// 全角空格
		} while (strTrimBefore != strTrimAfter);
		return strTrimAfter;
	}

	/**
	 * 当且仅当两个字符串都不为空时，以指定分隔符连接两个字符串
	 */
	public static String join(CharSequence delimiter, String str1, String str2) {
		if (isNullOrEmpty(str1)) {
			str1 = "";
		}
		if (isNullOrEmpty(str2)) {
			str2 = "";
		}
		if (str1.equals("")) {
			return str2;
		} else if (str2.equals("")) {
			return str1;
		} else {
			return String.join(delimiter, str1, str2);
		}
	}

	public static String padLeft(String str, int length, char ch) {
		if (isNullOrEmpty(str))
			str = "";
		int diff = length - str.length();
		if (diff <= 0) {
			return str;
		}

		char[] chs = new char[length];
		System.arraycopy(str.toCharArray(), 0, chs, diff, str.length());
		for (int i = 0; i < diff; i++) {
			chs[i] = ch;
		}
		return new String(chs);
	}

	public static int toInt(String str) {
		try {
			return Integer.parseInt(str);
		} catch (Exception ex) {
			throw new BizException("整数转换失败: " + str);
		}
	}

	public static double toDouble(String str) {
		try {
			return Double.parseDouble(str);
		} catch (Exception ex) {
			throw new BizException("双精度转换失败: " + str);
		}
	}
}
