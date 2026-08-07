package com.hallo.api.file.dto;

import lombok.Data;
import lombok.experimental.Accessors;

@Data
@Accessors(chain = true)
public class FileInfo {
    private String fileUid;
    private String url;
    private String fileName;
    private Long fileSize;
    private String mimeType;

    /** true = 内联图片渲染（image segment），false = 文件卡片（file segment） */
    private boolean inlineImage;
}
