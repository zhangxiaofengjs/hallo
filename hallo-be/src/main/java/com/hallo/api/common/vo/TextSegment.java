package com.hallo.api.common.vo;

import com.fasterxml.jackson.annotation.JsonTypeName;
import com.hallo.api.common.enums.MessageSegmentType;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 文本消息片段
 *
 * @author shenshijia
 * @date 2026/08/05
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = false)
@JsonTypeName("text")
public class TextSegment extends MessageSegment {

    private String content;

    @Override
    public MessageSegmentType getType() {
        return MessageSegmentType.TEXT;
    }
}
