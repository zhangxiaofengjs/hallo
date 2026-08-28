// 前端通话状态机
export enum VoiceCallState {
  IDLE = 'idle',
  OUTGOING = 'outgoing',
  INCOMING = 'incoming',
  CONNECTING = 'connecting',
  CONNECTED = 'connected',
}

// 服务端通话状态（t_voice_call.c_status）
export enum VoiceCallStatus {
  RINGING = 0,
  CONNECTED = 1,
  ENDED = 2,
  REJECTED = 3,
  MISSED = 4,
  CANCELLED = 5,
  CALLEE_BUSY = 6,
}
