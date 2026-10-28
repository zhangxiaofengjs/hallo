package com.hallo.api.schedule;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.io.InputStream;
import java.util.List;
import java.util.Map;

import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.quartz.JobDataMap;
import org.quartz.SchedulerException;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.hallo.api.common.constants.HalloConstants;
import com.hallo.api.common.dto.User;
import com.hallo.api.common.enums.GroupRoleType;
import com.hallo.api.common.enums.UserScheduledTaskStatus;
import com.hallo.api.common.enums.UserType;
import com.hallo.api.schedule.dto.request.AddScheduledTaskRequest;
import com.hallo.api.schedule.job.UserScheduledTaskDispatchJobParam;
import com.hallo.api.schedule.mapper.UserScheduledTaskMapper;
import com.hallo.api.schedule.mapper.model.UserScheduledTaskModel;
import com.hallo.api.schedule.mapper.parameter.UserScheduledTaskParam;
import com.hallo.api.schedule.repository.UserScheduledTaskRepository;
import com.hallo.api.schedule.service.UserScheduledTaskScheduler;
import com.hallo.api.schedule.service.UserScheduledTaskService;
import com.hallo.api.shared.mapper.model.GroupRepositoryModel;
import com.hallo.api.shared.repository.GroupRepository;
import com.hallo.api.shared.repository.UserGroupRepository;
import com.hallo.batch.job.BaseBatchJob;
import com.hallo.batch.repository.BatchJobExecutionLogRepository;
import com.hallo.batch.scheduler.BatchSchedulerManager;
import com.hallo.fw.context.SecurityContext;
import com.hallo.fw.context.SpaceContext;
import com.hallo.fw.context.SpaceScope;
import com.hallo.fw.exception.BizException;

/**
 * 用户定时任务的空间口径：写操作由仓储按 {@link SpaceContext} 落空间；查询由调用方把 spaceId
 * 放进参数——请求路径取上下文，启动恢复不填（= 全部空间）。
 */
class UserScheduledTaskSpaceTest {
  private static final long SPACE_ID = 10L;
  private static final String SPACE_UID = "S1";
  private static final long TASK_ID = 7L;
  private static final long USER_ID = 3L;

  private UserScheduledTaskMapper mapper;
  private UserScheduledTaskRepository repository;

  @BeforeEach
  void setUp() {
    mapper = mock(UserScheduledTaskMapper.class);
    repository = new UserScheduledTaskRepository(mapper);
    SpaceContext.set(new SpaceScope(SPACE_ID, SPACE_UID));
  }

  @AfterEach
  void tearDown() {
    SpaceContext.clear();
    RequestContextHolder.resetRequestAttributes();
  }

  @Test
  void add_fillsSpaceFromContext() {
    UserScheduledTaskModel task = new UserScheduledTaskModel().setOwnerId(1L).setRequirement("喝水")
        .setCronExpression("0 0 9 * * ?");

    repository.add(task);

    ArgumentCaptor<UserScheduledTaskModel> captor = ArgumentCaptor.forClass(UserScheduledTaskModel.class);
    verify(mapper).add(captor.capture());
    assertEquals(Long.valueOf(SPACE_ID), captor.getValue().getSpaceId());
  }

  @Test
  void updateAndDelete_areScopedToCurrentSpace() {
    repository.update(new UserScheduledTaskModel().setId(TASK_ID).setRequirement("喝水"));
    repository.delete(TASK_ID);

    ArgumentCaptor<UserScheduledTaskModel> captor = ArgumentCaptor.forClass(UserScheduledTaskModel.class);
    verify(mapper).update(captor.capture());
    assertEquals(Long.valueOf(SPACE_ID), captor.getValue().getSpaceId());
    verify(mapper).delete(TASK_ID, SPACE_ID);
  }

  /** 写操作没有空间上下文一律拒绝：不能退化成跨空间写入 */
  @Test
  void writes_failWithoutSpaceContext() {
    SpaceContext.clear();

    assertThrows(IllegalStateException.class,
        () -> repository.add(new UserScheduledTaskModel().setOwnerId(1L)));
    assertThrows(IllegalStateException.class,
        () -> repository.update(new UserScheduledTaskModel().setId(TASK_ID)));
    assertThrows(IllegalStateException.class, () -> repository.delete(TASK_ID));
  }

  /** 仓储不自己填空间：调用方不填就是读全部空间（启动恢复），填了才限定 */
  @Test
  void getList_passesSpaceThrough() {
    repository.getList(new UserScheduledTaskParam().setStatus(UserScheduledTaskStatus.ACTIVE));

    ArgumentCaptor<UserScheduledTaskParam> captor = ArgumentCaptor.forClass(UserScheduledTaskParam.class);
    verify(mapper).getList(captor.capture());
    assertNull(captor.getValue().getSpaceId());
  }

  /** 请求路径的列表查询由服务层带上当前空间；不传会话范围时不限定提醒目标 */
  @Test
  void listTasks_scopesToCurrentSpace() {
    loginAs(USER_ID);
    when(mapper.getList(any())).thenReturn(List.of());
    UserScheduledTaskService service = newService(mock(GroupRepository.class),
        mock(UserGroupRepository.class));

    service.listTasks(null, null);

    ArgumentCaptor<UserScheduledTaskParam> captor = ArgumentCaptor.forClass(UserScheduledTaskParam.class);
    verify(mapper).getList(captor.capture());
    assertEquals(Long.valueOf(SPACE_ID), captor.getValue().getSpaceId());
    assertEquals(Long.valueOf(USER_ID), captor.getValue().getOwnerId());
    assertNull(captor.getValue().getChatType());
    assertNull(captor.getValue().getTargetId());
  }

  /** 从群里打开一览：按 c_chat_type=GROUP + c_target_id=群id 限定 */
  @Test
  void listTasks_groupChat_filtersByTargetGroup() {
    loginAs(USER_ID);
    GroupRepository groupRepository = mock(GroupRepository.class);
    when(groupRepository.getGroupList(any())).thenReturn(List.of(group(88L, "G88")));
    when(mapper.getList(any())).thenReturn(List.of());
    UserScheduledTaskService service = newService(groupRepository,
        mock(UserGroupRepository.class));

    service.listTasks("GROUP", "G88");

    ArgumentCaptor<UserScheduledTaskParam> captor = ArgumentCaptor.forClass(UserScheduledTaskParam.class);
    verify(mapper).getList(captor.capture());
    assertEquals(UserType.GROUP, captor.getValue().getChatType());
    assertEquals(Long.valueOf(88L), captor.getValue().getTargetId());
  }

  /** 群不存在 / 没带群标识：一览为空，不能退化成显示全部群的任务 */
  @Test
  void listTasks_groupChatWithoutGroup_returnsEmpty() {
    loginAs(USER_ID);
    GroupRepository groupRepository = mock(GroupRepository.class);
    when(groupRepository.getGroupList(any())).thenReturn(List.of());
    UserScheduledTaskService service = newService(groupRepository,
        mock(UserGroupRepository.class));

    assertTrue(service.listTasks("GROUP", "G404").isEmpty());
    assertTrue(service.listTasks("GROUP", null).isEmpty());
    verify(mapper, never()).getList(any());
  }

  /** 从私聊打开一览：按 c_chat_type=USER + c_target_id=归属用户限定 */
  @Test
  void listTasks_userChat_filtersByOwnerTarget() {
    loginAs(USER_ID);
    when(mapper.getList(any())).thenReturn(List.of());
    UserScheduledTaskService service = newService(mock(GroupRepository.class),
        mock(UserGroupRepository.class));

    service.listTasks("USER", null);

    ArgumentCaptor<UserScheduledTaskParam> captor = ArgumentCaptor.forClass(UserScheduledTaskParam.class);
    verify(mapper).getList(captor.capture());
    assertEquals(UserType.USER, captor.getValue().getChatType());
    assertEquals(Long.valueOf(USER_ID), captor.getValue().getTargetId());
  }

  /** 在群里建的任务：群 uid 解析成群 id 落库，提醒到点发回这个群 */
  @Test
  void addTask_groupChat_targetsThatGroup() {
    loginAs(USER_ID);
    GroupRepository groupRepository = mock(GroupRepository.class);
    UserGroupRepository userGroupRepository = mock(UserGroupRepository.class);
    when(groupRepository.getGroupList(any())).thenReturn(List.of(group(88L, "G88")));
    when(userGroupRepository.getRole(88L, USER_ID)).thenReturn(GroupRoleType.MEMBER);
    UserScheduledTaskService service = newService(groupRepository, userGroupRepository);

    service.addTask(newTask("GROUP", "G88"));

    ArgumentCaptor<UserScheduledTaskModel> captor = ArgumentCaptor.forClass(UserScheduledTaskModel.class);
    verify(mapper).add(captor.capture());
    assertEquals(UserType.GROUP, captor.getValue().getChatType());
    assertEquals(Long.valueOf(88L), captor.getValue().getTargetId());
  }

  /** 没带会话类型（私聊 / 一览里新建）：默认发给任务归属用户本人 */
  @Test
  void addTask_withoutChatType_targetsOwner() {
    loginAs(USER_ID);
    UserScheduledTaskService service = newService(mock(GroupRepository.class),
        mock(UserGroupRepository.class));

    service.addTask(newTask(null, null));

    ArgumentCaptor<UserScheduledTaskModel> captor = ArgumentCaptor.forClass(UserScheduledTaskModel.class);
    verify(mapper).add(captor.capture());
    assertEquals(UserType.USER, captor.getValue().getChatType());
    assertEquals(Long.valueOf(USER_ID), captor.getValue().getTargetId());
  }

  /** AI 工具线程没有登录上下文：按传入的用户 id 落库，并返回落库后的任务 */
  @Test
  void addTask_forOwner_usesGivenOwnerWithoutLoginContext() {
    UserScheduledTaskService service = newService(mock(GroupRepository.class),
        mock(UserGroupRepository.class));

    UserScheduledTaskModel task = service.addTask(USER_ID, newTask(null, null));

    ArgumentCaptor<UserScheduledTaskModel> captor = ArgumentCaptor.forClass(UserScheduledTaskModel.class);
    verify(mapper).add(captor.capture());
    assertEquals(Long.valueOf(USER_ID), captor.getValue().getOwnerId());
    assertEquals(UserType.USER, captor.getValue().getChatType());
    assertEquals(Long.valueOf(USER_ID), captor.getValue().getTargetId());
    assertEquals(Long.valueOf(USER_ID), task.getOwnerId());
  }

  /** 自己不在群里就不给建群提醒 */
  @Test
  void addTask_groupChat_rejectsNonMember() {
    loginAs(USER_ID);
    GroupRepository groupRepository = mock(GroupRepository.class);
    UserGroupRepository userGroupRepository = mock(UserGroupRepository.class);
    when(groupRepository.getGroupList(any())).thenReturn(List.of(group(88L, "G88")));
    UserScheduledTaskService service = newService(groupRepository, userGroupRepository);

    assertThrows(BizException.class, () -> service.addTask(newTask("GROUP", "G88")));
    verify(mapper, never()).add(any());
  }

  @Test
  void mapperXml_getListCarriesSpacePredicate() throws Exception {
    MappedStatement statement = parseMapper()
        .getMappedStatement("com.hallo.api.schedule.mapper.UserScheduledTaskMapper.getList");

    // 谓词长这样："c_space_id = ?"（列清单里是 "c_space_id," 带逗号，不会混）
    BoundSql withSpace = statement.getBoundSql(new UserScheduledTaskParam().setSpaceId(SPACE_ID));
    assertTrue(withSpace.getSql().contains("c_space_id = ?"));

    // 空间字段为空时不拼该谓词：启动恢复靠这个读全部空间
    BoundSql withoutSpace = statement.getBoundSql(new UserScheduledTaskParam());
    assertFalse(withoutSpace.getSql().contains("c_space_id = ?"));
  }

  @Test
  void mapperXml_insertAndDeleteCarrySpace() throws Exception {
    Configuration configuration = parseMapper();

    MappedStatement insert = configuration
        .getMappedStatement("com.hallo.api.schedule.mapper.UserScheduledTaskMapper.add");
    BoundSql insertSql = insert.getBoundSql(new UserScheduledTaskModel().setId(TASK_ID));
    assertTrue(insertSql.getSql().contains("c_space_id"));

    MappedStatement delete = configuration
        .getMappedStatement("com.hallo.api.schedule.mapper.UserScheduledTaskMapper.delete");
    BoundSql deleteSql = delete.getBoundSql(Map.of("id", TASK_ID, "spaceId", SPACE_ID));
    assertTrue(deleteSql.getSql().contains("c_space_id = ?"));

    MappedStatement update = configuration
        .getMappedStatement("com.hallo.api.schedule.mapper.UserScheduledTaskMapper.update");
    BoundSql updateSql = update.getBoundSql(new UserScheduledTaskModel().setId(TASK_ID));
    assertTrue(updateSql.getSql().contains("c_space_id = ?"));
  }

  /** 注册触发器时把任务ID与空间ID 放进作业参数（KEY_PARAM），并按任务时区注册 */
  @Test
  void register_putsTaskAndSpaceIntoJobParam() throws Exception {
    BatchSchedulerManager schedulerManager = mock(BatchSchedulerManager.class);
    UserScheduledTaskScheduler scheduler = new UserScheduledTaskScheduler(schedulerManager);
    UserScheduledTaskModel task = new UserScheduledTaskModel().setId(TASK_ID).setSpaceId(SPACE_ID)
        .setCronExpression("0 0 9 * * ?").setTimeZone("Asia/Tokyo");

    scheduler.register(task);

    ArgumentCaptor<JobDataMap> captor = ArgumentCaptor.forClass(JobDataMap.class);
    verify(schedulerManager).registerByCron(eq(scheduler.jobName(TASK_ID)),
        eq(HalloConstants.USER_TASK_JOB_GROUP), any(), eq("0 0 9 * * ?"), captor.capture(),
        eq("Asia/Tokyo"));
    JobDataMap dataMap = captor.getValue();
    assertEquals(1, dataMap.size());
    UserScheduledTaskDispatchJobParam param = (UserScheduledTaskDispatchJobParam) dataMap.get(BaseBatchJob.KEY_PARAM);
    assertEquals(Long.valueOf(TASK_ID), param.getTaskId());
    assertEquals(Long.valueOf(SPACE_ID), param.getSpaceId());
  }

  /** 任务行上没空间ID（没落库的对象）就别注册：触发器缺了空间，到点也不知道发去哪 */
  @Test
  void register_failsWithoutSpaceId() {
    BatchSchedulerManager schedulerManager = mock(BatchSchedulerManager.class);
    UserScheduledTaskScheduler scheduler = new UserScheduledTaskScheduler(schedulerManager);
    UserScheduledTaskModel task = new UserScheduledTaskModel().setId(TASK_ID)
        .setCronExpression("0 0 9 * * ?");

    assertThrows(SchedulerException.class, () -> scheduler.register(task));
    verifyNoInteractions(schedulerManager);
  }

  private void loginAs(long userId) {
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.setAttribute(SecurityContext.REQUEST_KEY_LOGIN_USER,
        new User().setId(userId).setUid("U" + userId));
    RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
  }

  private UserScheduledTaskService newService(GroupRepository groupRepository,
      UserGroupRepository userGroupRepository) {
    return new UserScheduledTaskService(repository, mock(BatchJobExecutionLogRepository.class),
        mock(BatchSchedulerManager.class), mock(UserScheduledTaskScheduler.class), groupRepository,
        userGroupRepository);
  }

  private AddScheduledTaskRequest newTask(String chatType, String targetUid) {
    AddScheduledTaskRequest request = new AddScheduledTaskRequest();
    request.setRequirement("开会");
    request.setCronExpression("0 0 9 * * ?");
    // 停用：不触发注册，测试只关心落库的目标
    request.setStatus(UserScheduledTaskStatus.UNACTIVE);
    request.setChatType(chatType);
    request.setTargetUid(targetUid);
    return request;
  }

  private GroupRepositoryModel group(long id, String uid) {
    GroupRepositoryModel group = new GroupRepositoryModel();
    group.setId(id);
    group.setUid(uid);
    return group;
  }

  private Configuration parseMapper() throws Exception {
    Configuration configuration = new Configuration();
    try (InputStream in = getClass().getClassLoader()
        .getResourceAsStream("mapper/api/schedule/UserScheduledTaskMapper.xml")) {
      new XMLMapperBuilder(in, configuration, "mapper/api/schedule/UserScheduledTaskMapper.xml",
          configuration.getSqlFragments()).parse();
    }
    return configuration;
  }
}
