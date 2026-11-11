package com.hallo.api.common.vo;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonTypeName;
import com.hallo.api.common.enums.MessageSegmentType;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 图片消息片段：媒体独立存储后，图片与 markdown 文本段并列保存；引用快照复用同一类型。
 *
 * <p>{@code block=true} 表示图片另起一行，组内后续图片 {@code block=false} 保持同行。
 *
 * @author zhangxiaofeng
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = false)
@JsonTypeName("image")
public class ImageSegment extends MessageSegment {

    /** 文件唯一标识 */
    private String fileUid;

    /** 文件访问 URL */
    private String url;

    /** 文件名 */
    private String fileName;

    /** 文件大小（字节） */
    private Long fileSize;

    /** MIME 类型 */
    private String mimeType;

    /** 是否独占一行（true=前面另起一行；连续同组图片仍在同一行） */
    private Boolean block;

    @JsonIgnore
    @Override
    public String getAsText() {
        if (url == null || url.isBlank()) {
            return fileName == null || fileName.isBlank() ? "[图片]" : "[图片] " + fileName;
        }
        return "![" + escapeMarkdownLabel(fileName) + "](" + escapeMarkdownUrl(url) + ")";
    }

    @JsonIgnore
    @Override
    public MessageSegmentType getType() {
        return MessageSegmentType.IMAGE;
    }
}
