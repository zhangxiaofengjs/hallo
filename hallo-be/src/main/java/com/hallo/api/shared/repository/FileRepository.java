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

  /**
   * 按 uid 查询（下载控制器专用：uid 全局唯一，无请求空间上下文，故不带 c_space_id）
   *
   * @param uid
   * @return
   */
  public FileRepositoryModel getFile(String uid) {
    FileRepositoryParam param = new FileRepositoryParam();
    param.setUids(Collections.singletonList(uid));
    List<FileRepositoryModel> list = fileRepositoryMapper.getList(param);
    return list.size() != 1 ? null : list.get(0);
  }

  /**
   * 添加文件记录
   *
   * @param file
   */
  public void add(FileRepositoryModel file) {
    fileRepositoryMapper.add(file);
  }

  /**
   * 按主键 ID 删除文件记录
   *
   * @param id
   * @return
   */
  public int delete(Long id) {
    return fileRepositoryMapper.delete(id, SpaceContext.requireSpaceId());
  }
}