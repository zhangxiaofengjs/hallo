package com.hallo.api.common.vo;

import com.fasterxml.jackson.annotation.JsonTypeName;
import com.hallo.api.common.enums.MessageSegmentType;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * Markdown 消息片段：内容按 Markdown 渲染。
 *
 * <p>用于 AI 机器人回复等富文本场景。区别于 {@link TextSegment}（纯文本逐行渲染），
 * 前端对本类型调用 Markdown 渲染器（marked + highlight.js）输出富文本，支持标题、
 * 列表、表格、代码块高亮等。
 *
 * @author zhangxiaofeng
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = false)
@JsonTypeName("markdown")
public class MarkdownSegment extends MessageSegment {

    /** Markdown 源码文本 */
    private String content;

    @Override
    public MessageSegmentType getType() {
        return MessageSegmentType.MARKDOWN;
    }
}
