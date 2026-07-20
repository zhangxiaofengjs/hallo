package com.hallo.api.file.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 消息中存储的文件引用内容（JSON 序列化格式）
 *
 * <pre>
 * {"fileUid": "uuid-xxx"}
 * </pre>
 *
 * @author shenshijia
 * @date 2026/07/17
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class FileContent {

    /** JSON 字段名常量 —— 序列化/反序列化的 key，全局唯一引用 */
    public static final String FILE_UID_KEY = "fileUid";

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @JsonProperty(FILE_UID_KEY)
    private String fileUid;

    /** 序列化为 JSON 字符串 */
    public String toJson() {
        try {
            return MAPPER.writeValueAsString(this);
        } catch (JsonProcessingException e) {
            throw new RuntimeException("文件内容序列化失败", e);
        }
    }

    /** 从 JSON 字符串反序列化 */
    public static FileContent fromJson(String json) {
        if (json == null || json.isEmpty()) {
            return null;
        }
        try {
            return MAPPER.readValue(json, FileContent.class);
        } catch (JsonProcessingException e) {
            return null;
        }
    }

    /** 创建 FileContent 实例 */
    public static FileContent of(String fileUid) {
        return new FileContent(fileUid);
    }
}
