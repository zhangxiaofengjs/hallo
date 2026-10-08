<template>
  <div class="homepage-container">
    <!-- 背景几何线框 -->
    <div class="bg-pattern"></div>

    <!-- CSS 3D 几何体 -->
    <div class="shapes-layer">
      <!-- 大立方体 -->
      <div class="cube-scene cube-scene-1">
        <div class="cube">
          <div class="face front"></div>
          <div class="face back"></div>
          <div class="face right"></div>
          <div class="face left"></div>
          <div class="face top"></div>
          <div class="face bottom"></div>
        </div>
      </div>

      <!-- 小立方体 -->
      <div class="cube-scene cube-scene-2">
        <div class="cube cube-small">
          <div class="face front"></div>
          <div class="face back"></div>
          <div class="face right"></div>
          <div class="face left"></div>
          <div class="face top"></div>
          <div class="face bottom"></div>
        </div>
      </div>

      <!-- 八面体 -->
      <div class="octahedron-scene">
        <div class="octahedron">
          <div class="tri tri-1"></div>
          <div class="tri tri-2"></div>
          <div class="tri tri-3"></div>
          <div class="tri tri-4"></div>
          <div class="tri tri-5"></div>
          <div class="tri tri-6"></div>
          <div class="tri tri-7"></div>
          <div class="tri tri-8"></div>
        </div>
      </div>

      <!-- 光点 -->
      <div class="glow-dot dot-1"></div>
      <div class="glow-dot dot-2"></div>
      <div class="glow-dot dot-3"></div>
    </div>

    <!-- 中心内容 -->
    <div class="center-content">
      <img src="/welcome.gif" alt="Welcome" class="welcome-character" />
      <h1 class="welcome-text">
        <span
          v-for="(ch, i) in welcomeChars"
          :key="i"
          class="char"
          :style="{ animationDelay: `${0.08 * i}s` }"
        >{{ ch }}</span>
      </h1>
      <p class="date-text">{{ formattedDate }}</p>
    </div>
  </div>
</template>

<script lang="ts" setup>
  import { computed } from 'vue'

  const welcomeText = '欢迎使用 Hallo'
  const welcomeChars = computed(() => welcomeText.split(''))

  const formattedDate = computed(() => {
    const today = new Date()
    const year = today.getFullYear()
    const month = String(today.getMonth() + 1).padStart(2, '0')
    const day = String(today.getDate()).padStart(2, '0')
    return `${year}年${month}月${day}日`
  })
</script>

<style lang="less" scoped>
  @import '@styles/variables.less';

  // ==================== 容器 ====================
  .homepage-container {
    position: relative;
    width: 100%;
    height: 100%;
    overflow: hidden;
    background: #f8f9fb;
    display: flex;
    align-items: center;
    justify-content: center;
  }

  // ===== 黑天模式 =====
  // 本页是路由级整页底色，而切空间一定会 router.replace('/') 跳回这里：
  // 硬编码的浅色会在深色聊天之上拍一整片近白，观感就是"闪一下"。
  // 与其它面板一致改用主题背景色（见 MainLayoutView / GlobalTopBar）。
  .v-theme--dark .homepage-container {
    background: rgb(var(--v-theme-background));
  }

  .v-theme--dark .welcome-text {
    color: rgba(255, 255, 255, 0.87);
  }

  .v-theme--dark .date-text {
    color: rgba(255, 255, 255, 0.45);
  }

  // ==================== 背景几何纹理 ====================
  .bg-pattern {
    position: absolute;
    inset: 0;
    pointer-events: none;
    opacity: 0.25;
    background-image:
      radial-gradient(circle at 20% 30%, rgba(97, 153, 221, 0.08) 0%, transparent 50%),
      radial-gradient(circle at 75% 65%, rgba(100, 120, 200, 0.06) 0%, transparent 50%),
      radial-gradient(circle at 50% 50%, rgba(97, 153, 221, 0.04) 0%, transparent 60%);
  }

  // ==================== CSS 3D 立方体 ====================
  .cube-scene {
    position: absolute;
    perspective: 500px;
    pointer-events: none;
  }

  .cube-scene-1 {
    top: 18%;
    left: 10%;
    width: 50px;
    height: 50px;
  }

  .cube-scene-2 {
    bottom: 22%;
    right: 12%;
    width: 32px;
    height: 32px;
  }

  .cube {
    position: relative;
    width: 100%;
    height: 100%;
    transform-style: preserve-3d;
    animation: cube-spin 12s linear infinite;
  }

  .cube-small {
    animation: cube-spin-small 9s linear infinite reverse;
  }

  .face {
    position: absolute;
    width: 100%;
    height: 100%;
    border: 1.5px solid rgba(97, 153, 221, 0.18);
    background: rgba(97, 153, 221, 0.04);
    border-radius: 2px;
  }

  .cube .front  { transform: translateZ(25px); }
  .cube .back   { transform: rotateY(180deg) translateZ(25px); }
  .cube .right  { transform: rotateY(90deg) translateZ(25px); }
  .cube .left   { transform: rotateY(-90deg) translateZ(25px); }
  .cube .top    { transform: rotateX(90deg) translateZ(25px); }
  .cube .bottom { transform: rotateX(-90deg) translateZ(25px); }

  .cube-small .front  { transform: translateZ(16px); border-color: rgba(100, 120, 200, 0.2); background: rgba(100, 120, 200, 0.05); }
  .cube-small .back   { transform: rotateY(180deg) translateZ(16px); border-color: rgba(100, 120, 200, 0.2); background: rgba(100, 120, 200, 0.05); }
  .cube-small .right  { transform: rotateY(90deg) translateZ(16px); border-color: rgba(100, 120, 200, 0.2); background: rgba(100, 120, 200, 0.05); }
  .cube-small .left   { transform: rotateY(-90deg) translateZ(16px); border-color: rgba(100, 120, 200, 0.2); background: rgba(100, 120, 200, 0.05); }
  .cube-small .top    { transform: rotateX(90deg) translateZ(16px); border-color: rgba(100, 120, 200, 0.2); background: rgba(100, 120, 200, 0.05); }
  .cube-small .bottom { transform: rotateX(-90deg) translateZ(16px); border-color: rgba(100, 120, 200, 0.2); background: rgba(100, 120, 200, 0.05); }

  @keyframes cube-spin {
    0%   { transform: rotateX(0deg) rotateY(0deg); }
    100% { transform: rotateX(360deg) rotateY(540deg); }
  }

  @keyframes cube-spin-small {
    0%   { transform: rotateX(0deg) rotateY(0deg); }
    100% { transform: rotateX(-360deg) rotateY(480deg); }
  }

  // ==================== CSS 3D 八面体 ====================
  .octahedron-scene {
    position: absolute;
    top: 55%;
    left: 20%;
    width: 36px;
    height: 36px;
    perspective: 400px;
    pointer-events: none;
  }

  .octahedron {
    position: relative;
    width: 100%;
    height: 100%;
    transform-style: preserve-3d;
    animation: octa-spin 14s ease-in-out infinite;
  }

  .tri {
    position: absolute;
    width: 0;
    height: 0;
    border-left: 18px solid transparent;
    border-right: 18px solid transparent;
    border-bottom: 31px solid rgba(97, 153, 221, 0.06);
    transform-origin: 50% 100%;
  }

  .tri-1 { transform: rotateY(0deg) rotateX(54.7deg) translateZ(15px); border-bottom-color: rgba(97, 153, 221, 0.07); }
  .tri-2 { transform: rotateY(90deg) rotateX(54.7deg) translateZ(15px); border-bottom-color: rgba(97, 153, 221, 0.05); }
  .tri-3 { transform: rotateY(180deg) rotateX(54.7deg) translateZ(15px); border-bottom-color: rgba(97, 153, 221, 0.07); }
  .tri-4 { transform: rotateY(270deg) rotateX(54.7deg) translateZ(15px); border-bottom-color: rgba(97, 153, 221, 0.05); }
  .tri-5 { transform: rotateY(0deg) rotateX(-54.7deg) translateZ(15px) rotateX(180deg); border-bottom-color: rgba(100, 120, 200, 0.05); }
  .tri-6 { transform: rotateY(90deg) rotateX(-54.7deg) translateZ(15px) rotateX(180deg); border-bottom-color: rgba(100, 120, 200, 0.04); }
  .tri-7 { transform: rotateY(180deg) rotateX(-54.7deg) translateZ(15px) rotateX(180deg); border-bottom-color: rgba(100, 120, 200, 0.05); }
  .tri-8 { transform: rotateY(270deg) rotateX(-54.7deg) translateZ(15px) rotateX(180deg); border-bottom-color: rgba(100, 120, 200, 0.04); }

  @keyframes octa-spin {
    0%   { transform: rotateX(30deg) rotateY(0deg); }
    50%  { transform: rotateX(-30deg) rotateY(180deg); }
    100% { transform: rotateX(30deg) rotateY(360deg); }
  }

  // ==================== 光点 ====================
  .glow-dot {
    position: absolute;
    border-radius: 50%;
    pointer-events: none;
  }

  .dot-1 {
    width: 6px;
    height: 6px;
    top: 30%;
    right: 28%;
    background: rgba(97, 153, 221, 0.5);
    box-shadow: 0 0 12px rgba(97, 153, 221, 0.3);
    animation: dot-pulse 3s ease-in-out infinite;
  }

  .dot-2 {
    width: 4px;
    height: 4px;
    top: 65%;
    left: 30%;
    background: rgba(100, 130, 200, 0.45);
    box-shadow: 0 0 8px rgba(100, 130, 200, 0.25);
    animation: dot-pulse 3.5s ease-in-out 1s infinite;
  }

  .dot-3 {
    width: 5px;
    height: 5px;
    top: 15%;
    left: 40%;
    background: rgba(97, 153, 221, 0.4);
    box-shadow: 0 0 10px rgba(97, 153, 221, 0.2);
    animation: dot-pulse 4s ease-in-out 2s infinite;
  }

  @keyframes dot-pulse {
    0%, 100% { opacity: 0.3; transform: scale(1); }
    50% { opacity: 0.9; transform: scale(1.8); }
  }

  // ==================== 中心内容 ====================
  .center-content {
    position: relative;
    z-index: 10;
    display: flex;
    flex-direction: column;
    align-items: center;
    text-align: center;
  }

  .welcome-character {
    width: 180px;
    height: auto;
    margin-bottom: 20px;
    object-fit: contain;
    animation: character-float 4s ease-in-out infinite;
    filter: drop-shadow(0 4px 24px rgba(97, 153, 221, 0.1));
  }

  @keyframes character-float {
    0%, 100% { transform: translateY(0); }
    50% { transform: translateY(-6px); }
  }

  .welcome-text {
    font-size: 28px;
    font-weight: 600;
    margin-bottom: 12px;
    color: #2c3e50;
    letter-spacing: 2px;
    display: flex;
    justify-content: center;
  }

  .char {
    display: inline-block;
    animation: char-bounce 0.6s cubic-bezier(0.34, 1.56, 0.64, 1) both;
    white-space: pre;
  }

  @keyframes char-bounce {
    0% {
      opacity: 0;
      transform: translateY(24px) scale(0.3);
    }
    100% {
      opacity: 1;
      transform: translateY(0) scale(1);
    }
  }

  .date-text {
    font-size: 14px;
    color: #94a3b8;
    letter-spacing: 1.5px;
    animation: char-bounce 0.6s cubic-bezier(0.34, 1.56, 0.64, 1) 0.9s both;
  }
</style>
