package com.hallo.api.common.enums.typehandler;

import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.Collections;
import java.util.List;

import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectWriter;
import com.hallo.api.common.vo.MessageSegment;

/**
 * PostgreSQL jsonb 类型与 List&lt;MessageSegment&gt; 之间的双向转换。
 * 写入时用 setObject(i, jsonStr, OTHER) 让 JDBC 驱动自动处理；
 * 读取时用 getString 拿到原始 JSON 后反序列化。
 * 不直接依赖 PGobject，避免 compile-scope 问题。
 *
 * @author shenshijia
 * @date 2026/08/04
 */
public class JsonbTypeHandler extends BaseTypeHandler<List<MessageSegment>> {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final TypeReference<List<MessageSegment>> TYPE_REF =
            new TypeReference<List<MessageSegment>>() {};
    /**
     * 必须用 writerFor(TYPE_REF) 而不是 writeValueAsString(list)：
     * 根级 List 的泛型在运行时已擦除，Jackson 不知道元素基类是 MessageSegment，
     * 会按元素运行时类型直接序列化，从而漏掉 @JsonTypeInfo 生成的 "type" 字段。
     */
    private static final ObjectWriter WRITER = MAPPER.writerFor(TYPE_REF);

    @Override
    public void setNonNullParameter(PreparedStatement ps, int i,
            List<MessageSegment> parameter, JdbcType jdbcType) throws SQLException {
        try {
            String json = serialize(parameter);
            ps.setObject(i, json, Types.OTHER);
        } catch (JsonProcessingException e) {
            throw new SQLException("Failed to serialize segments to jsonb", e);
        }
    }

    /** 包内可见，供单测验证根级 MessageSegment 列表会带 type 字段 */
    static String serialize(List<MessageSegment> segments) throws JsonProcessingException {
        return WRITER.writeValueAsString(segments);
    }

    @Override
    public List<MessageSegment> getNullableResult(ResultSet rs, String columnName)
            throws SQLException {
        String json = rs.getString(columnName);
        return parseJson(json);
    }

    @Override
    public List<MessageSegment> getNullableResult(ResultSet rs, int columnIndex)
            throws SQLException {
        String json = rs.getString(columnIndex);
        return parseJson(json);
    }

    @Override
    public List<MessageSegment> getNullableResult(CallableStatement cs, int columnIndex)
            throws SQLException {
        String json = cs.getString(columnIndex);
        return parseJson(json);
    }

    private List<MessageSegment> parseJson(String json) {
        if (json == null || json.isEmpty()) {
            return Collections.emptyList();
        }
        try {
            return MAPPER.readValue(json, TYPE_REF);
        } catch (Exception e) {
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            throw new RuntimeException(
                String.format("Failed to parse jsonb [%s]: %s (detail: %s)",
                    json.substring(0, Math.min(json.length(), 200)),
                    e.getClass().getSimpleName(), cause.getMessage()), e);
        }
    }
}
