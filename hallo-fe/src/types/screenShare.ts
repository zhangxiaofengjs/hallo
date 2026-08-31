import type { UserEnum } from '@/enums/userEnum'
import type { HttpResponse } from '.'
import type { User } from './user'

/** 分享对端（UI 展示用最小字段集，来电 offer 仅携带 fromUid 时的兜底） */
export interface SharePeer {
  uid: string
  type: UserEnum
  nickname?: string
  avatar?: string
}

// ============ 屏幕分享信令（STOMP） ============

/** 屏幕分享信令类型（服务器 → 客户端） */
export type ShareSignalType = 'offer' | 'answer' | 'reject' | 'cancel' | 'hangup' | 'missed'

/** 屏幕分享信令事件（服务器 → 客户端，/user/{uid}/screenshare） */
export interface ShareSignalEvent {
  type: ShareSignalType
  shareUid: string
  /** 发送方 uid（观看端据此解析分享方身份） */
  fromUid?: string
  /** SDP（offer/answer 时） */
  sdp?: string
  /** 仅 offer 时携带（观看端据此参与信令鉴权） */
  shareToken?: string
  /** 是否网络异常导致挂断（hangup 时） */
  networkError?: boolean
}

/** 屏幕分享信令（客户端 → 服务器，/server/share.{type}） */
export interface ShareSignalRequest {
  shareUid: string
  fromUid: string
  shareToken: string
  sdp?: string
  networkError?: boolean
}

// ============ REST ============

/** 发起分享响应数据 */
export interface ShareInitiateData {
  shareUid: string
  shareToken: string
  calleeBusy: boolean
}
export type ShareInitiateResponse = HttpResponse<ShareInitiateData>

/** 当前进行中分享（WS 重连对账） */
export interface ShareActiveData {
  shareUid: string
  status: number
  shareToken: string
  peer: User
}
export type ShareActiveResponse = HttpResponse<ShareActiveData | null>