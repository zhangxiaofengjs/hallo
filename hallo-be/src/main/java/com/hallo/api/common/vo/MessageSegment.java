package com.hallo.api.common.vo;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.annotation.JsonTypeInfo.As;
import com.fasterxml.jackson.annotation.JsonTypeInfo.Id;
import com.hallo.api.common.enums.MessageSegmentType;

/**
 * 消息内容片段基类，通过 Jackson 多态根据 type 字段反序列化到具体子类。
 * 每个子类只包含自己需要的字段，JSON 中不再有冗余 null。
 *
 * @author shenshijia
 * @date 2026/08/04
 */
@JsonTypeInfo(use = Id.NAME, include = As.PROPERTY, property = "type")
@JsonSubTypes({
    @JsonSubTypes.Type(value = ImageSegment.class, name = "image"),
    @JsonSubTypes.Type(value = FileSegment.class, name = "file"),
    @JsonSubTypes.Type(value = MentionSegment.class, name = "mention"),
    @JsonSubTypes.Type(value = MentionAllSegment.class, name = "mention-all"),
    @JsonSubTypes.Type(value = AnnouncementSegment.class, name = "announcement"),
    @JsonSubTypes.Type(value = CheckinSegment.class, name = "checkin"),
    @JsonSubTypes.Type(value = NoticeSegment.class, name = "notice"),
    @JsonSubTypes.Type(value = MarkdownSegment.class, name = "markdown"),
    @JsonSubTypes.Type(value = QuoteSegment.class, name = "quote"),
})
public abstract class MessageSegment {

  public abstract MessageSegmentType getType();

  /**
   * 该片段可参与文本提取的内容（默认无文本）。
   * 子类按自身语义返回：markdown 源码、@昵称、图片/文件 markdown 链接等。
   */
  @JsonIgnore
  public String getAsText() {
    return "";
  }

  /** markdown 链接文字转义 */
  protected static String escapeMarkdownLabel(String value) {
    return value == null ? ""
        : value.replace("\\", "\\\\").replace("[", "\\[").replace("]", "\\]");
  }

  /** markdown 链接目标转义 */
  protected static String escapeMarkdownUrl(String value) {
    return value == null ? ""
        : value.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)");
  }
}
