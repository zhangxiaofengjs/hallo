import type { UserEnum } from '@/enums/userEnum'
import type { HttpResponse } from '.'
import type { User } from './user'

/** 通话对端（UI 展示用最小字段集，来电 offer 仅携带 fromUid 时的兜底） */
export interface VoiceCallPeer {
  uid: string
  type: UserEnum
  nickname?: string
  avatar?: string
}

// ============ 语音通话信令（STOMP） ============

/** 语音通话信令类型（服务器 → 客户端） */
export type VoiceSignalType = 'offer' | 'answer' | 'reject' | 'hangup' | 'cancel' | 'missed'

/** 语音通话信令事件（服务器 → 客户端，/user/{uid}/voice） */
export interface VoiceCallEvent {
  type: VoiceSignalType
  callUid: string
  /** 发送方 uid（被叫端据此解析主叫身份） */
  fromUid?: string
  /** SDP（offer/answer 时） */
  sdp?: string
  /** 仅 offer 时携带（被叫据此参与信令鉴权） */
  callToken?: string
  /** 是否网络异常导致挂断（hangup 时） */
  networkError?: boolean
}

/** 语音通话信令（客户端 → 服务器，/server/voice.{type}） */
export interface VoiceSignalRequest {
  callUid: string
  fromUid: string
  callToken: string
  sdp?: string
  networkError?: boolean
}

// ============ REST ============

/** 发起通话响应数据 */
export interface VoiceCallInitiateData {
  callUid: string
  callToken: string
  calleeBusy: boolean
}
export type VoiceCallInitiateResponse = HttpResponse<VoiceCallInitiateData>

/** 当前进行中通话（WS 重连对账） */
export interface VoiceCallActiveData {
  callUid: string
  status: number
  callToken: string
  peer: User
}
export type VoiceCallActiveResponse = HttpResponse<VoiceCallActiveData | null>

/** 最近通话记录 */
export interface VoiceCallRecentData {
  callUid: string
  status: number
  endReason?: number
  durationSeconds?: number
  createdTime?: string
}
export type VoiceCallRecentResponse = HttpResponse<VoiceCallRecentData[]>
