package com.hallo.api.file.service;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.hallo.api.shared.mapper.model.DocumentNodeRepositoryModel;

/**
 * TODO 权限未仔细做 二期再说
 * 节点可见性索引：一次性载入「目标节点 + 祖先链」，供批量判定。
 * <p>
 * 规则：从节点自身向上逐层判定，<b>非公开节点</b>仅管理员放行；任一层不放行即不可见。
 * 公开节点（c_public = true）对该空间所有成员放行。未知节点、断链一律不可见（fail-closed）。
 */
public final class NodeVisibilityIndex {

  private final Map<Long, DocumentNodeRepositoryModel> nodes;

  private NodeVisibilityIndex(Map<Long, DocumentNodeRepositoryModel> nodes) {
    this.nodes = nodes;
  }

  public static NodeVisibilityIndex of(List<DocumentNodeRepositoryModel> nodes) {
    Map<Long, DocumentNodeRepositoryModel> nodeMap = new HashMap<>();
    if (nodes != null) {
      for (DocumentNodeRepositoryModel node : nodes) {
        if (node != null && node.getId() != null) {
          nodeMap.put(node.getId(), node);
        }
      }
    }
    return new NodeVisibilityIndex(nodeMap);
  }

  /**
   * 节点对当前用户是否可见。null 或不在索引里的节点一律不可见。
   */
  public boolean isVisible(FileAccessContext ctx, Long nodeId) {
    if (ctx == null || nodeId == null) {
      return false;
    }
    if (ctx.globalAdmin() || ctx.spaceAdmin()) {
      return true;
    }
    DocumentNodeRepositoryModel current = nodes.get(nodeId);
    if (current == null) {
      return false;
    }
    Set<Long> visited = new HashSet<>();
    while (true) {
      if (!visited.add(current.getId())) {
        return false;
      }
      if (!current.isPublic()) {
        return false;
      }
      Long parentId = current.getParentId();
      if (parentId == null) {
        return true;
      }
      DocumentNodeRepositoryModel parent = nodes.get(parentId);
      if (parent == null) {
        return false;
      }
      current = parent;
    }
  }
}
