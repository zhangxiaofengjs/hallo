package com.hallo.api.shared.repository;

import java.util.Collections;
import java.util.List;

import org.springframework.stereotype.Repository;

import com.hallo.api.shared.mapper.DocumentNodeRepositoryMapper;
import com.hallo.api.shared.mapper.model.DocumentNodeRepositoryModel;
import com.hallo.api.shared.mapper.parameter.DocumentNodeRepositoryParam;
import com.hallo.fw.context.SpaceContext;

import lombok.RequiredArgsConstructor;

/**
 * 文档节点仓储：文件夹与文件条目同表，c_path 为冗余物化路径。
 * <p>
 * 查询一律显式传 spaceId（{@code /file/**} 下载没有空间上下文）；写入的 spaceId 缺省时取
 * {@link SpaceContext}，审计字段由调用方在 model 上填好。
 */
@Repository
@RequiredArgsConstructor
public class DocumentNodeRepository {
  private final DocumentNodeRepositoryMapper documentNodeRepositoryMapper;

  public void add(DocumentNodeRepositoryModel model) {
    if (model.getSpaceId() == null) {
      model.setSpaceId(SpaceContext.requireSpaceId());
    }
    documentNodeRepositoryMapper.add(model);
  }

  /**
   * 按 uid 查询（下载解析专用：uid 全局唯一，/file/** 没有空间上下文）
   */
  public DocumentNodeRepositoryModel getNode(String uid) {
    List<DocumentNodeRepositoryModel> list = documentNodeRepositoryMapper
        .getList(new DocumentNodeRepositoryParam().setUid(uid));
    return list.size() == 1 ? list.get(0) : null;
  }

  /** 按主键查询：c_id 全局唯一，无需再按空间过滤 */
  public DocumentNodeRepositoryModel getNode(Long id) {
    List<DocumentNodeRepositoryModel> list = documentNodeRepositoryMapper
        .getList(new DocumentNodeRepositoryParam().setId(id));
    return list.size() == 1 ? list.get(0) : null;
  }

  /**
   * 受限判定取祖先链：路径由 uid 组成，一次 IN 查询即可（c_uid 全局唯一）。
   */
  public List<DocumentNodeRepositoryModel> getList(List<String> uids) {
    if (uids == null || uids.isEmpty()) {
      return Collections.emptyList();
    }
    return getList(new DocumentNodeRepositoryParam().setUids(uids));
  }

  /** 通用查询：条件由调用方按 {@link DocumentNodeRepositoryParam} 拼装 */
  public List<DocumentNodeRepositoryModel> getList(DocumentNodeRepositoryParam param) {
    return documentNodeRepositoryMapper.getList(param);
  }

  /** 子树：自身 + 所有后代（按物化路径前缀） */
  public List<DocumentNodeRepositoryModel> getSubNodes(Long spaceId, String path) {
    return documentNodeRepositoryMapper.getList(new DocumentNodeRepositoryParam()
        .setSpaceId(spaceId)
        .setPathPrefix(path));
  }

  /** 回收站：该空间全部已删除节点（按删除时间倒序） */
  public List<DocumentNodeRepositoryModel> getTrashNodes(Long spaceId) {
    return documentNodeRepositoryMapper.getList(new DocumentNodeRepositoryParam()
        .setSpaceId(spaceId)
        .setDeleted(true));
  }

  /** 物理删除（彻底删除用，c_id 为全局唯一主键，无需再按空间过滤） */
  public int delete(List<Long> ids) {
    if (ids == null || ids.isEmpty()) {
      return 0;
    }
    return documentNodeRepositoryMapper.delete(ids);
  }

  public int update(DocumentNodeRepositoryModel model) {
    if (model.getSpaceId() == null) {
      model.setSpaceId(SpaceContext.requireSpaceId());
    }
    return documentNodeRepositoryMapper.update(model);
  }
}
