package com.hallo.api.common.vo;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonTypeName;
import com.hallo.api.common.enums.MessageSegmentType;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 引用消息片段：被引用消息的内容以快照形式随消息一起存储，渲染时不再查询原消息。
 *
 * <p>{@code messageId} 仅用于定位/跳转；原消息被删除或撤回后引用仍可正常显示。
 * {@code content} 为结构化消息段快照（MARKDOWN/IMAGE/FILE/QUOTE），按原顺序与层级递归渲染，
 * 因此「引用的引用」可正常嵌套显示。
 *
 * @author zhangxiaofeng
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = false)
@JsonTypeName("quote")
public class QuoteSegment extends MessageSegment {

    /** 递归提取文本的最大深度（防御异常数据造成栈过深） */
    private static final int MAX_TEXT_DEPTH = 16;

    /** 被引用消息 id（仅用于定位/跳转；为空表示原消息未入库） */
    private Long messageId;

    /** 被引用消息发送者 uid */
    private String fromUid;

    /** 被引用消息发送者昵称（发送时快照） */
    private String fromNickname;

    /** 被引用消息发送者头像（发送时快照，可空） */
    private String fromAvatar;

    /** 被引用消息时间（epoch 毫秒） */
    private Long timestamp;

    /** 引用内容快照（结构化消息段：MARKDOWN/IMAGE/FILE/QUOTE） */
    private List<MessageSegment> content;

    /**
     * 递归提取引用快照中的所有文本：各段通过自身的 {@link MessageSegment#getAsText()} 提供文本，
     * 内层引用继续递归。
     */
    @JsonIgnore
    @Override
    public String getAsText() {
        StringBuilder text = new StringBuilder();
        appendAsText(content, text, 0);
        return text.toString();
    }

    private static void appendAsText(List<MessageSegment> segments, StringBuilder text, int depth) {
        if (segments == null || depth > MAX_TEXT_DEPTH) {
            return;
        }
        for (MessageSegment segment : segments) {
            if (segment instanceof QuoteSegment quote) {
                appendAsText(quote.getContent(), text, depth + 1);
            } else {
                text.append(segment.getAsText());
            }
        }
    }

    @JsonIgnore
    @Override
    public MessageSegmentType getType() {
        return MessageSegmentType.QUOTE;
    }
}
