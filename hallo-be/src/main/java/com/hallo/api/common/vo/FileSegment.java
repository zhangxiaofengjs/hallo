package com.hallo.api.common.vo;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonTypeName;
import com.hallo.api.common.enums.MessageSegmentType;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 文件消息片段。
 *
 * <p>普通消息发送前会把文件折进 {@link MarkdownSegment} 的文件链接，因此顶层消息内容一般不含
 * 本类型；改为媒体独立存储后，文件以本类型保留，显示为文件卡片。
 *
 * @author zhangxiaofeng
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = false)
@JsonTypeName("file")
public class FileSegment extends MessageSegment {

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

    /** 是否独占一行 */
    private Boolean block;

    @JsonIgnore
    @Override
    public String getAsText() {
        if (url == null || url.isBlank()) {
            return fileName == null || fileName.isBlank() ? "[文件]" : "[文件] " + fileName;
        }
        return "[" + escapeMarkdownLabel(fileName) + "](" + escapeMarkdownUrl(url) + ")";
    }

    @JsonIgnore
    @Override
    public MessageSegmentType getType() {
        return MessageSegmentType.FILE;
    }
}
