package com.hallo.api.common.vo;

import com.fasterxml.jackson.annotation.JsonIgnore;

import com.fasterxml.jackson.annotation.JsonTypeName;
import com.hallo.api.common.enums.MessageSegmentType;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 群聊 @所有人 消息片段
 *
 * @author shenshijia
 * @date 2026/08/10
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = false)
@JsonTypeName("mention-all")
public class MentionAllSegment extends MessageSegment {

    @JsonIgnore
    @Override
    public String getAsText() {
        return "@所有人";
    }

    @JsonIgnore
    @Override
    public MessageSegmentType getType() {
        return MessageSegmentType.MENTION_ALL;
    }
}
