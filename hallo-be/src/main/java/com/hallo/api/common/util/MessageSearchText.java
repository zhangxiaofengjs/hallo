package com.hallo.api.common.util;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.hallo.api.common.enums.MessageSegmentType;
import com.hallo.api.common.vo.AnnouncementSegment;
import com.hallo.api.common.vo.MarkdownSegment;
import com.hallo.api.common.vo.MentionAllSegment;
import com.hallo.api.common.vo.MentionSegment;
import com.hallo.api.common.vo.MessageSegment;
import com.hallo.api.common.vo.NoticeSegment;

/**
 * Canonical search text used only for message indexing.
 * Different semantic parts are separated by US so an accidental concatenation never matches.
 */
public final class MessageSearchText {
  static final char PART_SEPARATOR = 0x1F;
  private static final String PART_SEPARATOR_TEXT = String.valueOf(PART_SEPARATOR);

  private static final Pattern MEDIA_LINK = Pattern.compile(
      "(!?)\\[((?:\\\\.|[^\\[\\]\\\\])*)\\]\\((\\S+?)(?:\\s+[\"'][^)]*[\"'])?(?:\\s+\"[^\"]*\")?\\)");
  private static final Pattern ESCAPED_CHAR = Pattern.compile("\\\\(.)");
  private static final Pattern FENCE_LINE = Pattern.compile("\\s{0,3}(`{3,}|~{3,}).*");
  private static final Pattern HEADING_PREFIX = Pattern.compile("^\\s{0,3}#{1,6}\\s*");
  private static final Pattern BLOCKQUOTE_PREFIX = Pattern.compile("^\\s{0,3}(?:>\\s*)+");
  private static final Pattern LIST_PREFIX = Pattern.compile("^\\s*(?:[-*+]|\\d+\\.)\\s+");
  private static final Pattern HORIZONTAL_RULE = Pattern.compile("^\\s{0,3}(?:-{3,}|\\*{3,}|_{3,})\\s*$");
  private static final Pattern MARK_PAIRS = Pattern.compile("\\*\\*|__|~~|\\+\\+");
  private static final Pattern MARK_SINGLE = Pattern.compile("[*_~]");
  private static final Pattern WHITESPACE = Pattern.compile("[ \\t\\r]+");

  private MessageSearchText() {
  }

  public static String build(List<MessageSegment> segments) {
    if (segments == null || segments.isEmpty()) {
      return "";
    }

    StringBuilder text = new StringBuilder();
    for (MessageSegment segment : segments) {
      if (segment instanceof MarkdownSegment markdown) {
        appendMarkdown(text, markdown.getContent());
      } else if (segment instanceof MentionSegment mention) {
        appendPart(text, mention.getNickname());
      } else if (segment instanceof MentionAllSegment) {
        appendPart(text, "@所有人");
      } else if (segment instanceof AnnouncementSegment announcement
          && !Integer.valueOf(1).equals(announcement.getDeleted())) {
        appendPart(text, announcement.getContent());
      } else if (segment instanceof NoticeSegment notice && !isVoiceCallNotice(notice.getContent())) {
        appendPart(text, notice.getContent());
      }
    }
    return text.toString();
  }

  private static void appendMarkdown(StringBuilder text, String source) {
    if (source == null || source.isBlank()) {
      return;
    }

    boolean inFence = false;
    for (String line : source.split("\\R", -1)) {
      Matcher fence = FENCE_LINE.matcher(line);
      if (fence.matches()) {
        inFence = !inFence;
        continue;
      }
      if (inFence) {
        appendPart(text, line);
        continue;
      }
      appendMarkdownLine(text, line);
    }
  }

  private static void appendMarkdownLine(StringBuilder text, String source) {
    if (source.isBlank()) {
      return;
    }
    Matcher matcher = MEDIA_LINK.matcher(source);
    int cursor = 0;
    while (matcher.find()) {
      appendMarkdownText(text, source.substring(cursor, matcher.start()));
      if (shouldIndexMarkdownLink(matcher)) {
        appendPart(text, unescape(matcher.group(2)));
      }
      cursor = matcher.end();
    }
    appendMarkdownText(text, source.substring(cursor));
  }

  private static void appendPart(StringBuilder text, String part) {
    if (part == null || part.isBlank()) {
      return;
    }
    String value = WHITESPACE.matcher(part).replaceAll(" ").trim().replace(PART_SEPARATOR_TEXT, " ");
    if (value.isEmpty()) {
      return;
    }
    if (!text.isEmpty()) {
      text.append(PART_SEPARATOR);
    }
    text.append(value);
  }

  private static void appendMarkdownText(StringBuilder text, String source) {
    if (HORIZONTAL_RULE.matcher(source).matches()) {
      return;
    }
    String line = BLOCKQUOTE_PREFIX.matcher(source).replaceFirst("");
    line = LIST_PREFIX.matcher(HEADING_PREFIX.matcher(line).replaceFirst("")).replaceFirst("");
    if (line.isBlank()) {
      return;
    }
    String[] pieces = line.split("`", -1);
    StringBuilder plain = new StringBuilder();
    for (int i = 0; i < pieces.length; i++) {
      if (i % 2 == 1) {
        plain.append(unescape(pieces[i]));
      } else {
        plain.append(stripInlineMarks(unescape(pieces[i])));
      }
    }
    appendPart(text, plain.toString());
  }

  private static String stripInlineMarks(String source) {
    String value = MARK_PAIRS.matcher(source).replaceAll("");
    value = MARK_SINGLE.matcher(value).replaceAll("");
    return ESCAPED_CHAR.matcher(value).replaceAll("$1");
  }

  private static String unescape(String value) {
    return value == null ? "" : ESCAPED_CHAR.matcher(value).replaceAll("$1");
  }

  /** 图片不进入搜索索引；文件等链接只索引显示文本，URL 始终不进入搜索索引。 */
  private static boolean shouldIndexMarkdownLink(Matcher matcher) {
    boolean image = "!".equals(matcher.group(1));
    return !image;
  }

  /** 通话结果提示属于系统状态，不作为聊天正文进入搜索索引。 */
  private static boolean isVoiceCallNotice(String content) {
    return content != null && content.startsWith("通话");
  }
}
