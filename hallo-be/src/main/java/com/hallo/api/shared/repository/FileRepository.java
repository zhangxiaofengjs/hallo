package com.hallo.api.shared.repository;

import java.util.Collections;
import java.util.List;

import org.springframework.stereotype.Repository;

import com.hallo.api.shared.mapper.FileRepositoryMapper;
import com.hallo.api.shared.mapper.model.FileRepositoryModel;
import com.hallo.api.shared.mapper.parameter.FileRepositoryParam;
import com.hallo.fw.context.SpaceContext;

import lombok.RequiredArgsConstructor;

/**
 * @author shenshijia
 * @date 2026/07/17
 */
@Repository
@RequiredArgsConstructor
public class FileRepository {
  private final FileRepositoryMapper fileRepositoryMapper;

  /** 按 uid 查询（下载控制器专用） */
  public FileRepositoryModel getFile(String uid) {
    FileRepositoryParam param = new FileRepositoryParam();
    param.setUids(Collections.singletonList(uid));
    List<FileRepositoryModel> list = fileRepositoryMapper.getList(param);
    return list.size() != 1 ? null : list.get(0);
  }

  /** 添加文件记录 */
  public void add(FileRepositoryModel file) {
    fileRepositoryMapper.add(file);
  }

  /** 按主键取物理文件 */
  public FileRepositoryModel getFile(Long id) {
    if (id == null) {
      return null;
    }
    List<FileRepositoryModel> list = fileRepositoryMapper
        .getList(new FileRepositoryParam().setId(id));
    return list.size() == 1 ? list.get(0) : null;
  }

  /** 批量取物理文件（列表页避免 N+1） */
  public List<FileRepositoryModel> getFiles(List<Long> ids) {
    if (ids == null || ids.isEmpty()) {
      return Collections.emptyList();
    }
    return fileRepositoryMapper.getList(new FileRepositoryParam().setIds(ids));
  }

  /** 按主键 ID 删除文件记录 */
  public int delete(Long id) {
    return fileRepositoryMapper.delete(id, SpaceContext.requireSpaceId());
  }
}
