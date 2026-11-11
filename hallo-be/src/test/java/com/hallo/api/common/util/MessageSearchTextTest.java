package com.hallo.api.common.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.hallo.api.common.vo.MarkdownSegment;
import com.hallo.api.common.vo.MentionSegment;
import com.hallo.api.common.vo.NoticeSegment;
import com.hallo.api.common.vo.QuoteSegment;

class MessageSearchTextTest {
  @Test
  void buildsRenderedMarkdownWithoutSyntax() {
    String text = MessageSearchText.build(List.of(new MarkdownSegment("**项目**计划")));
    assertEquals("项目计划", text);
  }

  @Test
  void separatesAdjacentSegments() {
    String text = MessageSearchText.build(
        List.of(
            new MarkdownSegment("请看"),
            new MentionSegment("u-1", "张三"),
            new MarkdownSegment("看看")
        )
    );
    assertTrue(text.contains("请看"));
    assertTrue(text.contains("张三"));
    assertTrue(text.contains("看看"));
    assertFalse(text.contains("请看张三"));
  }

  @Test
  void separatesMarkdownLines() {
    String text = MessageSearchText.build(List.of(new MarkdownSegment("log\nin")));
    assertFalse(text.contains("login"));
  }

  @Test
  void keepsCodeCharactersAndSkipsMediaLinks() {
    String text = MessageSearchText.build(
        List.of(new MarkdownSegment("```java\nC++\n```\n![报告](/file/report.png)"))
    );
    assertTrue(text.contains("C++"));
    assertFalse(text.contains("report.png"));
  }

  @Test
  void indexesFileNameButNotFileUrl() {
    String text = MessageSearchText.build(
        List.of(new MarkdownSegment("[报告.pdf](/file/upload-id)"))
    );
    assertEquals("报告.pdf", text);
    assertFalse(text.contains("/file/"));
    assertFalse(text.contains("upload-id"));
  }

  @Test
  void indexesLinkTextButNotLinkUrl() {
    String text = MessageSearchText.build(
        List.of(new MarkdownSegment("[需求文档](https://example.com/report.pdf)"))
    );
    assertEquals("需求文档", text);
    assertFalse(text.contains("example.com"));
  }

  @Test
  void skipsVoiceCallNotices() {
    assertEquals("", MessageSearchText.build(
        List.of(new NoticeSegment("通话已取消")))
    );
    assertEquals("普通通知", MessageSearchText.build(
        List.of(new NoticeSegment("普通通知")))
    );
  }

  @Test
  void stripsStructuralMarkdownMarkers() {
    String text = MessageSearchText.build(
        List.of(new MarkdownSegment("> 引用内容\n\n- 列表内容\n\n---\n"))
    );
    assertEquals("引用内容\u001F列表内容", text);
  }

  @Test
  void indexesQuoteSnapshotText() {
    String text = MessageSearchText.build(List.of(new QuoteSegment(
        1L, "u-1", "张三", null, 1700000000000L,
        List.of(
            new MarkdownSegment("**引用内容**"),
            new MarkdownSegment("> 内层引用")))));
    assertTrue(text.contains("引用内容"));
    assertTrue(text.contains("内层引用"));
  }
}
