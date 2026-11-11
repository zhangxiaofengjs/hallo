package com.hallo.api.common.enums.typehandler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hallo.api.common.vo.MarkdownSegment;
import com.hallo.api.common.vo.MessageSegment;
import com.hallo.api.common.vo.QuoteSegment;

/** 根级 List&lt;MessageSegment&gt; 序列化必须保留多态 type 字段。 */
class JsonbTypeHandlerTest {

  private final ObjectMapper mapper = new ObjectMapper();

  @Test
  void serializesRootLevelSegmentsWithType() throws Exception {
    List<MessageSegment> segments = List.of(
        new MarkdownSegment("111"),
        new QuoteSegment(1L, "u-1", "张三", null, 1L,
            List.of(new MarkdownSegment("引用内容"))));

    String json = JsonbTypeHandler.serialize(segments);
    JsonNode root = mapper.readTree(json);

    assertTrue(root.get(0).has("type"));
    assertEquals("markdown", root.get(0).get("type").asText());
    assertTrue(root.get(1).has("type"));
    assertEquals("quote", root.get(1).get("type").asText());

    List<MessageSegment> parsed = mapper.readValue(
        json, new TypeReference<List<MessageSegment>>() {});
    assertTrue(parsed.get(0) instanceof MarkdownSegment);
    assertTrue(parsed.get(1) instanceof QuoteSegment);
  }
}
