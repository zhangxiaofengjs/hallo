package com.hallo.api.shared.repository;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;

import org.springframework.stereotype.Repository;

import com.hallo.api.shared.mapper.FileRepositoryMapper;
import com.hallo.api.shared.mapper.model.FileRepositoryModel;
import com.hallo.api.shared.mapper.parameter.FileRepositoryParam;

import lombok.RequiredArgsConstructor;

/**
 * @author shenshijia
 * @date 2026/07/17
 */
@Repository
@RequiredArgsConstructor
public class FileRepository {
    private final FileRepositoryMapper fileRepositoryMapper;

    public List<FileRepositoryModel> list(FileRepositoryParam param) {
        if (param == null) {
            param = new FileRepositoryParam();
        }
        return fileRepositoryMapper.list(param);
    }

    /** 按主键 ID 查询 */
    public FileRepositoryModel getById(Long id) {
        FileRepositoryParam param = new FileRepositoryParam();
        param.setIds(Collections.singletonList(id));
        List<FileRepositoryModel> list = fileRepositoryMapper.list(param);
        return list.isEmpty() ? null : list.get(0);
    }

    /** 按业务 UID 查询 */
    public FileRepositoryModel getByUid(String uid) {
        FileRepositoryParam param = new FileRepositoryParam();
        param.setUids(Collections.singletonList(uid));
        List<FileRepositoryModel> list = fileRepositoryMapper.list(param);
        return list.isEmpty() ? null : list.get(0);
    }

    /** 按业务 UID 批量查询 */
    public List<FileRepositoryModel> getByUids(List<String> uids) {
        FileRepositoryParam param = new FileRepositoryParam();
        param.setUids(uids);
        return fileRepositoryMapper.list(param);
    }

    /** 按用户 ID + 相对路径查询（用于头像删除等场景） */
    public FileRepositoryModel getByUserIdAndRelativePath(Integer userId, String relativePath) {
        FileRepositoryParam param = new FileRepositoryParam();
        param.setUserId(userId);
        param.setRelativePath(relativePath);
        List<FileRepositoryModel> list = fileRepositoryMapper.list(param);
        return list.isEmpty() ? null : list.get(0);
    }

    /** 查询指定日期前创建的文件（用于过期清理） */
    public List<FileRepositoryModel> findExpired(LocalDateTime createdBefore) {
        FileRepositoryParam param = new FileRepositoryParam();
        param.setCreatedBefore(createdBefore);
        return fileRepositoryMapper.list(param);
    }

    public void add(FileRepositoryModel file) {
        fileRepositoryMapper.add(file);
    }

    public int delete(Long id) {
        return fileRepositoryMapper.deleteById(id);
    }
}