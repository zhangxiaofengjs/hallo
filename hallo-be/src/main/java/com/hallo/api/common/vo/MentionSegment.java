package com.hallo.api.common.vo;

import com.fasterxml.jackson.annotation.JsonIgnore;

import com.fasterxml.jackson.annotation.JsonTypeName;
import com.hallo.api.common.enums.MessageSegmentType;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * @提醒消息片段
 *
 * @author shenshijia
 * @date 2026/08/05
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = false)
@JsonTypeName("mention")
public class MentionSegment extends MessageSegment {

    private String userUid;

    /** 被 @ 成员昵称（发送端填充并随消息持久化，供通知/气泡展示，避免回退显示 UID） */
    private String nickname;

    @JsonIgnore
    @Override
    public String getAsText() {
        String name = nickname == null || nickname.isBlank() ? userUid : nickname;
        return name == null || name.isBlank() ? "" : "@" + name;
    }

    @JsonIgnore
    @Override
    public MessageSegmentType getType() {
        return MessageSegmentType.MENTION;
    }
}
