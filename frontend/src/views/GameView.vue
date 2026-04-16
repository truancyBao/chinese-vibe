<script setup lang="ts">
import { ref, computed, onMounted, onUnmounted, watch, nextTick } from 'vue'
import { useChessStore } from '@/stores/chessStore'
import { PieceColor } from '@/types/chess'
import ChessBoard from '@/components/ChessBoard.vue'
import { logger } from '@/utils/logger'

const chessStore = useChessStore()

// 设置状态
const selectedColor = ref<'red' | 'black'>('red')
const selectedDifficulty = ref(5)
const aiCountdown = ref(0)
const aiThinkingDuration = ref(0)
let aiCountdownTimer: number | null = null

// 通知状态
const notification = ref({
  show: false,
  message: '',
  type: 'info' as 'info' | 'warning' | 'success'
})

const notificationMeta = computed(() => {
  const { message, type } = notification.value

  if (message.includes('绝杀')) {
    return {
      icon: '杀',
      title: '绝杀',
      detail: '胜负已定，棋局结束。',
      tone: 'checkmate'
    }
  }

  if (message.includes('困毙')) {
    return {
      icon: '困',
      title: '困毙',
      detail: '对方无子可走，棋局结束。',
      tone: 'checkmate'
    }
  }

  if (message.includes('将军')) {
    return {
      icon: '将',
      title: '将军',
      detail: '将军',
      tone: 'check'
    }
  }

  if (type === 'success') {
    return {
      icon: '胜',
      title: '对局结果',
      detail: message,
      tone: 'success'
    }
  }

  return {
    icon: '讯',
    title: '对局提示',
    detail: message,
    tone: 'info'
  }
})

// 显示通知
function showNotification(message: string, type: 'info' | 'warning' | 'success' = 'info') {
  notification.value = { show: true, message, type }
  setTimeout(() => {
    notification.value.show = false
  }, 1000)
}

const difficulties = [
  { value: 5, label: '简单 (5秒)' },
  { value: 10, label: '中等 (10秒)' },
  { value: 30, label: '困难 (30秒)' },
  { value: 60, label: '大师 (60秒)' }
]

onMounted(() => {
  chessStore.loadGameState()
  selectedColor.value = chessStore.playerColor === PieceColor.RED ? 'red' : 'black'
  selectedDifficulty.value = chessStore.difficulty
})

onUnmounted(() => {
  stopAiCountdown()
})

// 监听游戏结束
watch(() => chessStore.isGameOver, (isOver) => {
  if (isOver) {
    if (chessStore.gameOverReason === 'checkmate') {
      showNotification('绝杀！', 'warning')
      return
    }
    if (chessStore.gameOverReason === 'stalemate') {
      showNotification('困毙！', 'warning')
      return
    }

    const message = chessStore.winner === chessStore.playerColor ? '恭喜你获胜！' : 'AI获胜！'
    showNotification(message, 'success')
  }
})

// 监听将军状态
watch(() => chessStore.isCheck, (isCheck) => {
  if (isCheck && !chessStore.isCheckmate) {
    showNotification('将军！', 'warning')
  }
})

// 监听绝杀状态
watch(() => chessStore.isCheckmate, (isCheckmate) => {
  if (isCheckmate && chessStore.gameOverReason === 'checkmate') {
    showNotification('绝杀！', 'warning')
  }
})

const difficultyText = computed(() => {
  const texts: Record<number, string> = {
    5: '简单',
    10: '中等',
    30: '困难',
    60: '大师'
  }
  return texts[chessStore.difficulty] || '未知'
})

const currentTurnText = computed(() => {
  return chessStore.currentTurn === 'red' ? '红方' : '黑方'
})

const playerColorText = computed(() => {
  return chessStore.playerColor === 'red' ? '执红' : '执黑'
})

const aiCountdownText = computed(() => {
  if (!chessStore.isAiThinking) {
    return '0 秒'
  }
  return `${Math.ceil(aiCountdown.value)} 秒`
})

function stopAiCountdown() {
  if (aiCountdownTimer !== null) {
    clearInterval(aiCountdownTimer)
    aiCountdownTimer = null
  }
}

function startAiCountdown(duration: number) {
  stopAiCountdown()
  aiThinkingDuration.value = duration
  const startTime = Date.now()
  aiCountdown.value = duration

  aiCountdownTimer = window.setInterval(() => {
    const elapsedSeconds = (Date.now() - startTime) / 1000
    const remainingSeconds = Math.max(0, aiThinkingDuration.value - elapsedSeconds)
    aiCountdown.value = remainingSeconds

    if (remainingSeconds <= 0) {
      stopAiCountdown()
    }
  }, 1000)
}

watch(
  () => chessStore.isAiThinking,
  (isThinking) => {
    if (isThinking) {
      startAiCountdown(chessStore.difficulty)
      return
    }

    stopAiCountdown()
    aiCountdown.value = 0
  }
)

watch(selectedDifficulty, (difficulty) => {
  if (difficulty !== chessStore.difficulty) {
    chessStore.setDifficulty(difficulty)
  }
})

function newGame() {
  const color = selectedColor.value === 'red' ? PieceColor.RED : PieceColor.BLACK
  logger.info('新游戏开始', { selectedColor: selectedColor.value, playerColor: color })
  
  chessStore.setPlayerColor(color)
  chessStore.setDifficulty(selectedDifficulty.value)
  
  // 等待状态更新后，手动触发AI检查
  nextTick(() => {
    logger.debug('newGame nextTick检查', {
      currentTurn: chessStore.currentTurn,
      aiColor: chessStore.aiColor,
      playerColor: chessStore.playerColor,
      isGameOver: chessStore.isGameOver,
      shouldAiMove: chessStore.currentTurn === chessStore.aiColor && !chessStore.isGameOver
    })
    
    if (chessStore.currentTurn === chessStore.aiColor && !chessStore.isGameOver) {
      logger.info('触发AI走棋')
      chessStore.makeAiMove()
    } else {
      logger.debug('条件不满足，AI不走棋')
    }
  })
}

function undo() {
  if (chessStore.moveHistory.length === 0) {
    showNotification('没有可以悔棋的步骤', 'info')
    return
  }
  chessStore.undoMove()
  // 如果是AI回合，再悔一步
  if (chessStore.currentTurn === chessStore.aiColor) {
    chessStore.undoMove()
  }
  
  // 悔棋后如果轮到AI走棋，触发AI
  nextTick(() => {
    if (chessStore.currentTurn === chessStore.aiColor && !chessStore.isGameOver) {
      chessStore.makeAiMove()
    }
  })
}
</script>

<template>
  <div class="game-container">
    <!-- 悬浮通知 -->
    <transition name="notification">
      <div v-if="notification.show" class="notification-float" :class="notificationMeta.tone">
        <div class="notification-glow"></div>
        <div class="notification-badge">{{ notificationMeta.icon }}</div>
        <div class="notification-content">
          <div class="notification-title">{{ notificationMeta.title }}</div>
          <div class="notification-detail">{{ notificationMeta.detail }}</div>
        </div>
      </div>
    </transition>
    
    <div class="game-layout">
      <!-- 左侧面板 -->
      <div class="left-panel">
        <!-- 游戏设置 -->
        <div class="card">
          <h2 class="panel-title">游戏设置</h2>
          
          <div class="form-group">
            <label class="form-label">选择你的棋子颜色</label>
            <div class="color-selection">
              <button 
                class="color-btn"
                :class="{ active: selectedColor === 'red' }"
                @click="selectedColor = 'red'"
              >
                <span class="piece-icon red-piece">帅</span>
                <span>执红先行</span>
              </button>
              <button 
                class="color-btn"
                :class="{ active: selectedColor === 'black' }"
                @click="selectedColor = 'black'"
              >
                <span class="piece-icon black-piece">将</span>
                <span>执黑后行</span>
              </button>
            </div>
          </div>
          
          <div class="form-group">
            <label class="form-label">选择难度</label>
            <div class="difficulty-selection">
              <button 
                v-for="diff in difficulties"
                :key="diff.value"
                class="difficulty-btn"
                :class="{ active: selectedDifficulty === diff.value }"
                @click="selectedDifficulty = diff.value"
              >
                {{ diff.label }}
              </button>
            </div>
          </div>
        </div>
        
        <!-- 操作按钮 -->
        <div class="card">
          <h2 class="panel-title">操作</h2>
          
          <div class="button-group">
            <button class="btn btn-primary" @click="newGame">
              新游戏
            </button>
            <button class="btn btn-secondary" @click="undo">
              悔棋
            </button>
          </div>
        </div>
      </div>
      
      <!-- 棋盘区域 -->
      <div class="board-area">
        <ChessBoard />
      </div>
      
      <!-- 右侧面板 -->
      <div class="right-panel">
        <!-- 游戏信息 -->
        <div class="card">
          <h2 class="panel-title">游戏信息</h2>
          
          <div class="info-item">
            <span class="info-label">当前回合:</span>
            <span class="info-value" :class="chessStore.currentTurn">
              {{ currentTurnText }}
            </span>
          </div>
          
          <div class="info-item">
            <span class="info-label">你的颜色:</span>
            <span class="info-value" :class="chessStore.playerColor">
              {{ playerColorText }}
            </span>
          </div>
          
          <div class="info-item">
            <span class="info-label">游戏难度:</span>
            <span class="info-value">{{ difficultyText }}</span>
          </div>
          
          <div class="info-item">
            <span class="info-label">步数:</span>
            <span class="info-value">{{ chessStore.moveHistory.length }}</span>
          </div>
          
          <div class="info-item" v-if="chessStore.isCheck">
            <span class="info-label">状态:</span>
            <span class="info-value check-status">将军!</span>
          </div>
        </div>
        
        <!-- AI 状态 -->
        <div class="card">
          <h2 class="panel-title">AI 状态</h2>
          
          <div class="info-item">
            <span class="info-label">AI状态:</span>
            <span class="info-value">
              {{ chessStore.isAiThinking ? '思考中...' : '空闲' }}
            </span>
          </div>
          
          <div class="info-item">
            <span class="info-label">搜索深度:</span>
            <span class="info-value">{{ chessStore.aiSearchDepth }}</span>
          </div>

          <div class="info-item">
            <span class="info-label">剩余时间:</span>
            <span class="info-value">{{ aiCountdownText }}</span>
          </div>
        </div>
        
        <!-- 走棋记录 -->
        <div class="card">
          <h2 class="panel-title">走棋记录</h2>
          <div class="move-history">
            <div 
              v-for="(move, index) in chessStore.moveHistory"
              :key="index"
              class="move-item"
            >
              <span class="move-number">{{ Math.floor(index / 2) + 1 }}{{ index % 2 === 0 ? '.' : '..' }}</span>
              <span class="move-notation">{{ move.notation }}</span>
              <span v-if="move.captured" class="move-capture">吃</span>
            </div>
            <div v-if="chessStore.moveHistory.length === 0" class="no-moves">
              暂无走棋记录
            </div>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.game-container {
  min-height: 100vh;
  padding: 5px;
}

.game-layout {
  display: flex;
  justify-content: center;
  align-items: flex-start;
  gap: 15px;
  max-width: 1000px;
  margin: 0 auto;
}

.left-panel, .right-panel {
  width: 180px;
  flex-shrink: 0;
}

.board-area {
  flex-shrink: 0;
}

.panel-title {
  font-size: 14px;
  font-weight: 600;
  color: #1f2937;
  margin-bottom: 10px;
  padding-bottom: 6px;
  border-bottom: 2px solid #e5e7eb;
}

.form-group {
  margin-bottom: 12px;
}

.form-label {
  display: block;
  font-weight: 500;
  color: #374151;
  margin-bottom: 6px;
  font-size: 12px;
}

.color-selection {
  display: flex;
  gap: 6px;
}

.color-btn {
  display: flex;
  flex-direction: column;
  align-items: center;
  padding: 8px 10px;
  border: 2px solid #e5e7eb;
  border-radius: 8px;
  background: white;
  cursor: pointer;
  transition: all 0.2s;
  flex: 1;
}

.color-btn:hover {
  border-color: #4f46e5;
  background: #f5f3ff;
}

.color-btn.active {
  border-color: #4f46e5;
  background: #f5f3ff;
  box-shadow: 0 0 0 3px rgba(79, 70, 229, 0.1);
}

.piece-icon {
  font-size: 22px;
  font-weight: bold;
  margin-bottom: 4px;
}

.red-piece {
  color: #dc2626;
}

.black-piece {
  color: #1f2937;
}

.difficulty-selection {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 6px;
}

.difficulty-btn {
  padding: 6px 4px;
  border: 2px solid #e5e7eb;
  border-radius: 6px;
  background: white;
  cursor: pointer;
  transition: all 0.2s;
  font-weight: 500;
  font-size: 11px;
}

.difficulty-btn:hover {
  border-color: #4f46e5;
  background: #f5f3ff;
}

.difficulty-btn.active {
  border-color: #4f46e5;
  background: #4f46e5;
  color: white;
}

.info-item {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 5px 0;
  border-bottom: 1px solid #f3f4f6;
  font-size: 12px;
}

.info-item:last-child {
  border-bottom: none;
}

.info-label {
  font-weight: 500;
  color: #6b7280;
}

.info-value {
  font-weight: 600;
  color: #1f2937;
}

.info-value.red {
  color: #dc2626;
}

.info-value.black {
  color: #1f2937;
}

.check-status {
  color: #dc2626 !important;
  animation: pulse 1s infinite;
}

@keyframes pulse {
  0% {
    opacity: 1;
  }
  50% {
    opacity: 0.5;
  }
  100% {
    opacity: 1;
  }
}

.button-group {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.button-group .btn {
  width: 100%;
}

.move-history {
  max-height: 300px;
  overflow-y: auto;
  font-size: 11px;
}

.move-item {
  display: flex;
  align-items: center;
  gap: 4px;
  padding: 4px 0;
  border-bottom: 1px solid #f3f4f6;
  font-size: 12px;
}

.move-item:hover {
  background: #f9fafb;
}

.move-number {
  font-weight: 500;
  color: #6b7280;
  width: 32px;
  flex-shrink: 0;
}

.move-notation {
  font-weight: 600;
  color: #1f2937;
  flex: 1;
  font-family: 'KaiTi', 'STKaiti', '楷体', serif;
  font-size: 13px;
}

.move-capture {
  color: #dc2626;
  font-size: 11px;
  font-weight: 600;
  background: #fee2e2;
  padding: 1px 4px;
  border-radius: 3px;
}

.no-moves {
  text-align: center;
  color: #9ca3af;
  padding: 20px 0;
}

/* 悬浮通知样式 */
.notification-float {
  position: fixed;
  top: 50%;
  left: 50%;
  transform: translate(-50%, -50%);
   display: flex;
   align-items: center;
   gap: 18px;
   padding: 18px 24px;
   border-radius: 20px;
   color: #fffdf7;
   z-index: 1000;
   box-shadow: 0 20px 60px rgba(25, 24, 22, 0.32);
   min-width: 280px;
   max-width: 340px;
   overflow: hidden;
   border: 1px solid rgba(255, 248, 234, 0.18);
   backdrop-filter: blur(12px);
}

.notification-glow {
   position: absolute;
   inset: 0;
   background: linear-gradient(135deg, rgba(255, 255, 255, 0.18), transparent 30%, rgba(255, 255, 255, 0.06) 65%, transparent 100%);
   pointer-events: none;
}

.notification-badge {
   position: relative;
   z-index: 1;
   width: 58px;
   height: 58px;
   border-radius: 50%;
   display: flex;
   align-items: center;
   justify-content: center;
   font-size: 30px;
   font-weight: 700;
   font-family: 'STKaiti', 'KaiTi', 'Noto Serif SC', serif;
   box-shadow: inset 0 1px 1px rgba(255, 255, 255, 0.58), 0 8px 20px rgba(0, 0, 0, 0.18);
}

.notification-content {
   position: relative;
   z-index: 1;
   display: flex;
   flex-direction: column;
   gap: 4px;
 }

.notification-title {
   font-size: 28px;
   line-height: 1;
   font-weight: 700;
   letter-spacing: 2px;
   text-shadow: 0 2px 10px rgba(0, 0, 0, 0.16);
}

.notification-detail {
   font-size: 13px;
   line-height: 1.4;
   color: rgba(255, 251, 242, 0.88);
   letter-spacing: 0.5px;
}

.notification-float.info {
   background: linear-gradient(135deg, rgba(50, 102, 206, 0.95), rgba(30, 64, 175, 0.92));
}

.notification-float.info .notification-badge {
   background: radial-gradient(circle at 30% 28%, #f4f8ff 0%, #dbeafe 40%, #93c5fd 100%);
   color: #1d4ed8;
}

.notification-float.check {
   background: linear-gradient(135deg, rgba(178, 52, 36, 0.96), rgba(126, 24, 27, 0.94));
   animation: notificationThreat 1.15s ease-in-out;
}

.notification-float.check .notification-badge {
   background: radial-gradient(circle at 30% 28%, #fff6ed 0%, #fed7aa 42%, #fb923c 100%);
   color: #9a3412;
}

.notification-float.checkmate {
   background: linear-gradient(135deg, rgba(120, 24, 28, 0.98), rgba(61, 8, 17, 0.96));
   animation: notificationThreat 1.2s ease-in-out;
}

.notification-float.checkmate .notification-badge {
   background: radial-gradient(circle at 30% 28%, #fff1f2 0%, #fecdd3 42%, #fb7185 100%);
   color: #9f1239;
}

.notification-float.success {
   background: linear-gradient(135deg, rgba(15, 118, 110, 0.95), rgba(5, 150, 105, 0.92));
}

.notification-float.success .notification-badge {
   background: radial-gradient(circle at 30% 28%, #f0fdf4 0%, #bbf7d0 42%, #4ade80 100%);
   color: #166534;
}

@keyframes notificationThreat {
   0%, 100% { transform: translate(-50%, -50%) scale(1); }
   45% { transform: translate(-50%, -50%) scale(1.04); }
   70% { transform: translate(-50%, -50%) scale(1.01); }
}

/* 通知过渡动画 */
.notification-enter-active,
.notification-leave-active {
   transition: opacity 0.28s ease, transform 0.28s ease, filter 0.28s ease;
}

.notification-enter-from,
.notification-leave-to {
   opacity: 0;
   transform: translate(-50%, calc(-50% - 10px)) scale(0.92);
   filter: blur(6px);
}

/* 响应式设计 */
@media (max-width: 900px) {
  .game-layout {
    flex-direction: column;
    align-items: center;
  }
  
  .left-panel, .right-panel {
    width: 100%;
    max-width: 540px;
  }
  
  .left-panel .card {
    display: flex;
    flex-wrap: wrap;
    gap: 20px;
  }
  
  .left-panel .card > * {
    flex: 1;
    min-width: 200px;
  }
}
</style>
