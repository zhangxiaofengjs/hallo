package com.hallo.api.common.vo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;

/** 引用快照的结构化存储与多态反序列化。 */
class QuoteSegmentTest {

  private final ObjectMapper mapper = new ObjectMapper();

  @Test
  void parsesPlainSegmentList() throws Exception {
    List<MessageSegment> list = mapper.readValue(
        "[{\"type\":\"image\",\"url\":\"/file/x\",\"block\":true},"
            + "{\"type\":\"markdown\",\"content\":\"y\"}]",
        new com.fasterxml.jackson.core.type.TypeReference<List<MessageSegment>>() {});
    assertTrue(list.get(0) instanceof ImageSegment);
    assertTrue(list.get(1) instanceof MarkdownSegment);
  }

  @Test
  void roundTripsStructuredContent() throws Exception {
    QuoteSegment inner = new QuoteSegment(2L, "u-2", "内层", null, 2L,
        List.of(new MarkdownSegment("内层文字")));
    QuoteSegment quote = new QuoteSegment(1L, "u-1", "外层", null, 1L,
        List.of(
            new MarkdownSegment("第一行\n第二行"),
            new ImageSegment("f-1", "/file/f-1", "a.png", 10L, "image/png", true),
            new FileSegment("f-2", "/file/f-2", "b.xlsx", 20L, "application/vnd.ms-excel", true),
            inner));

    String json = mapper.writeValueAsString(quote);
    MessageSegment segment = mapper.readValue(json, MessageSegment.class);
    assertTrue(segment instanceof QuoteSegment);

    QuoteSegment parsed = (QuoteSegment) segment;
    assertEquals(4, parsed.getContent().size());
    assertTrue(parsed.getContent().get(0) instanceof MarkdownSegment);
    assertTrue(parsed.getContent().get(1) instanceof ImageSegment);
    assertTrue(parsed.getContent().get(2) instanceof FileSegment);
    assertTrue(parsed.getContent().get(3) instanceof QuoteSegment);

    QuoteSegment parsedInner = (QuoteSegment) parsed.getContent().get(3);
    assertEquals("内层", parsedInner.getFromNickname());
    assertTrue(parsedInner.getContent().get(0) instanceof MarkdownSegment);
  }

  @Test
  void collectsAllTextRecursively() {
    QuoteSegment inner = new QuoteSegment(2L, "u-2", "内层", null, 2L,
        List.of(new MarkdownSegment("内层")));
    QuoteSegment quote = new QuoteSegment(1L, "u-1", "外层", null, 1L,
        List.of(
            new MarkdownSegment("外层 "),
            new ImageSegment("f-1", "/file/f-1", "a.png", 10L, "image/png", true),
            new FileSegment("f-2", "/file/f-2", "b.xlsx", 20L, "application/vnd.ms-excel", true),
            inner));

    assertEquals("外层 ![a.png](/file/f-1)[b.xlsx](/file/f-2)内层", quote.getAsText());
  }
}
