package com.hallo.api.common.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonTypeName;
import com.hallo.api.common.enums.MessageSegmentType;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 代码块消息片段
 *
 * @author shenshijia
 * @date 2026/08/17
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = false)
@JsonTypeName("code")
public class CodeSegment extends MessageSegment {

    /** 代码块文本（保留换行） */
    private String content;

    /** 代码语言（可选，如 js/python），缺省为纯文本代码块 */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String language;

    @Override
    public MessageSegmentType getType() {
        return MessageSegmentType.CODE;
    }
}
