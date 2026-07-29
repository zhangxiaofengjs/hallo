package com.hallo.api.file.storage;

import java.io.InputStream;
import org.springframework.web.multipart.MultipartFile;
import com.hallo.api.file.dto.FileInfo;

public interface FileStorageService {
    FileInfo store(MultipartFile file, String userUid);
    FileInfo storeAvatar(MultipartFile file, String userUid);
    void delete(String fileUrl);
    InputStream read(String fileUrl);
}
