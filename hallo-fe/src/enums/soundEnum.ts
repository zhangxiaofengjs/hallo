// 提示音枚举：映射到 useSoundPlayer 内部管理的各音频文件
export enum Sound {
  /** 语音通话回铃/来电（ringtone.mp3，循环播放） */
  Ring = 'ring',
  /** 屏幕分享等待提示（ding.mp3，循环播放） */
  ShareRing = 'shareRing',
  /** 通话/分享结束音（ringend.mp3，只播一遍） */
  End = 'end',
}