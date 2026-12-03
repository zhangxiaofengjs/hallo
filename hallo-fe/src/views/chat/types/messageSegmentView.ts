import type { MessageSegmentType } from '@/enums/messageEnum'
import type { Message, MessageSegment } from '@/types/message'

/**
 * 消息段视图的统一入参：只含数据，交互（灯箱、跳转、重新编辑等）由视图自行处理。
 * 各视图把 seg 收窄成自己的段类型；未用到的字段保持声明，便于动态组件统一传参。
 */
export interface SegmentViewProps<T extends { type: MessageSegmentType } = MessageSegment> {
  /** 本段数据 */
  seg: T
  /** 所在消息：需要会话信息的视图自行读取（如签到卡取 message.to.uid） */
  message: Message
  /** 是否与文字同排（仅 markdown 视图关心） */
  inline: boolean
}
