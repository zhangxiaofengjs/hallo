import { defineStore } from 'pinia'
import { ref } from 'vue'

/**
 * 「计划任务」弹窗的共享开关与新建任务时的默认提醒目标。
 *
 * 一览画面由 ScheduledTaskHost 挂在 MainLayoutView：机器人聊天输入栏的「计划任务」按钮、
 * 以及机器人侧推来的 SCHEDULED_TASK_LIST_OPEN 事件都从这里打开，避免沿组件树层层传事件
 * （同 userCardStore 的做法）。
 */
export const useScheduledTaskStore = defineStore('scheduled-task', () => {
  /** 一览画面是否可见 */
  const listVisible = ref(false)

  /** 从哪类会话打开的一览：一览只显示提醒发到这个会话的任务，新建任务也默认发这里（空 = 不限 / 私聊归属用户） */
  const listChatType = ref<string | null>(null)
  /** 群聊时当前群的 uid：一览按它限定 c_target_id，新建任务也用它 */
  const listTargetUid = ref<string | null>(null)

  /**
   * 打开「我的计划任务」一览画面
   *
   * @param chatType  从群聊打开时传 'GROUP'，私聊传 'USER'，缺省则显示全部任务
   * @param targetUid 群聊时当前群的 uid
   */
  function openList(chatType: string | null = null, targetUid: string | null = null) {
    listChatType.value = chatType
    listTargetUid.value = targetUid
    listVisible.value = true
  }

  return { listVisible, listChatType, listTargetUid, openList }
})
