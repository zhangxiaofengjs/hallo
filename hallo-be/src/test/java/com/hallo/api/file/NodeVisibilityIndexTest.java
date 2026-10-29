package com.hallo.api.file;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.hallo.api.file.service.FileAccessContext;
import com.hallo.api.file.service.NodeVisibilityIndex;
import com.hallo.api.shared.mapper.model.DocumentNodeRepositoryModel;

class NodeVisibilityIndexTest {

  private static NodeVisibilityIndex index(DocumentNodeRepositoryModel... nodes) {
    return NodeVisibilityIndex.of(List.of(nodes));
  }

  private static DocumentNodeRepositoryModel node(Long id, Long parentId, boolean publicVisible) {
    return new DocumentNodeRepositoryModel().setId(id).setParentId(parentId)
        .setPublicVisible(publicVisible).setCreatedUserId(1L);
  }

  private static FileAccessContext user(long userId) {
    return new FileAccessContext(userId, false, false);
  }

  @Test
  void nonPublicNodeBlocksMembers() {
    // 根(1) -> 薪资(2, 非公开) -> 工资条(3)
    NodeVisibilityIndex index =
        index(node(1L, null, true), node(2L, 1L, false), node(3L, 2L, true));

    assertFalse(index.isVisible(user(7L), 2L));
    assertFalse(index.isVisible(user(9L), 3L));
  }

  @Test
  void spaceAdminSeesNonPublicNode() {
    NodeVisibilityIndex index = index(node(1L, null, true), node(2L, 1L, false));

    assertTrue(index.isVisible(new FileAccessContext(5L, false, true), 2L));
  }

  @Test
  void publicTreeVisibleToEveryMember() {
    NodeVisibilityIndex index =
        index(node(1L, null, true), node(2L, 1L, true), node(3L, 2L, true));

    assertTrue(index.isVisible(user(9L), 3L));
  }

  @Test
  void unknownNodeOrBrokenChainIsNotVisible() {
    NodeVisibilityIndex index = index(node(1L, null, true));
    NodeVisibilityIndex broken = index(node(1L, null, true), node(2L, 99L, true));

    assertFalse(index.isVisible(user(9L), null));
    assertFalse(index.isVisible(user(9L), 99L));
    assertFalse(broken.isVisible(user(9L), 2L));
  }
}
