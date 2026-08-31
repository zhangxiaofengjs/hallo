// 前端分享状态机
export enum ScreenShareState {
  IDLE = 'idle',
  OUTGOING = 'outgoing',
  INCOMING = 'incoming',
  CONNECTING = 'connecting',
  CONNECTED = 'connected',
}

// 服务端分享状态（t_screen_share.c_status）
export enum ScreenShareServerStatus {
  INVITING = 0,
  SHARING = 1,
  ENDED = 2,
  REJECTED = 3,
  MISSED = 4,
  CANCELLED = 5,
  BUSY = 6,
}