<script setup lang="ts">
import { ref, computed, watch, onMounted, onUnmounted } from 'vue'
import { useChessStore } from '@/stores/chessStore'
import type { Position, Piece } from '@/types/chess'

const chessStore = useChessStore()

// 选中的棋子位置（视图坐标）
const selectedViewPos = ref<Position | null>(null)
// 有效移动位置（视图坐标）
const validViewMoves = ref<Position[]>([])
// 动画状态
const isShaking = ref(false)
const shakePosition = ref<Position | null>(null)
const isSelectedPieceShaking = ref(false)
const landingEffect = ref<Position | null>(null)
const captureEffect = ref<Position | null>(null)
let landingEffectTimer: number | null = null
let captureEffectTimer: number | null = null

// 棋盘样式
const boardStyle = {
  width: '484px',
  height: '540px',
  background: 'linear-gradient(145deg, #ddb784 0%, #c9975e 32%, #b78047 68%, #d1a06a 100%)',
  borderRadius: '14px',
  padding: '18px',
  boxShadow: '0 18px 42px rgba(49, 28, 9, 0.34), inset 0 1px 0 rgba(255, 244, 220, 0.6), inset 0 -6px 12px rgba(116, 70, 31, 0.18)',
  border: '1px solid rgba(107, 63, 25, 0.35)',
  position: 'relative' as const
}

const boardWrapperStyle = {
  width: '548px',
  height: '604px',
  position: 'relative' as const
}

const horizontalAxisLabels = ['1', '2', '3', '4', '5', '6', '7', '8', '9']
const verticalAxisLabels = ['一', '二', '三', '四', '五', '六', '七', '八', '九', '十']

// 从视图棋盘获取所有棋子
const viewPieces = computed(() => {
  const pieces: Piece[] = []
  const board = chessStore.board
  for (let row = 0; row < 10; row++) {
    for (let col = 0; col < 9; col++) {
      const piece = board[row][col]
      if (piece) {
        pieces.push(piece)
      }
    }
  }
  return pieces
})

// 棋盘网格线（固定不变）
const gridLines = computed(() => {
  const lines = []
  // 横线
  for (let i = 0; i < 10; i++) {
    lines.push({
      type: 'horizontal',
      y: i * 56 + 18,
      x1: 18,
      x2: 466
    })
  }
  // 竖线
  for (let i = 0; i < 9; i++) {
    if (i === 0 || i === 8) {
      lines.push({
        type: 'vertical',
        x: i * 56 + 18,
        y1: 18,
        y2: 522
      })
    } else {
      lines.push({
        type: 'vertical',
        x: i * 56 + 18,
        y1: 18,
        y2: 242
      })
      lines.push({
        type: 'vertical',
        x: i * 56 + 18,
        y1: 298,
        y2: 522
      })
    }
  }
  // 九宫格斜线
  lines.push({ type: 'diagonal', x1: 3 * 56 + 18, y1: 0 * 56 + 18, x2: 5 * 56 + 18, y2: 2 * 56 + 18 })
  lines.push({ type: 'diagonal', x1: 5 * 56 + 18, y1: 0 * 56 + 18, x2: 3 * 56 + 18, y2: 2 * 56 + 18 })
  lines.push({ type: 'diagonal', x1: 3 * 56 + 18, y1: 7 * 56 + 18, x2: 5 * 56 + 18, y2: 9 * 56 + 18 })
  lines.push({ type: 'diagonal', x1: 5 * 56 + 18, y1: 7 * 56 + 18, x2: 3 * 56 + 18, y2: 9 * 56 + 18 })
  return lines
})

// 获取棋子显示文本
function getPieceText(piece: Piece | null): string {
  if (!piece) return ''
  const texts: Record<string, Record<string, string>> = {
    red: {
      king: '帅',
      advisor: '仕',
      elephant: '相',
      horse: '马',
      rook: '车',
      cannon: '炮',
      pawn: '兵'
    },
    black: {
      king: '将',
      advisor: '士',
      elephant: '象',
      horse: '马',
      rook: '车',
      cannon: '炮',
      pawn: '卒'
    }
  }
  return texts[piece.color][piece.type]
}

// 棋子点击处理（使用视图坐标）
function handleCellClick(viewRow: number, viewCol: number) {
  const viewPos = { row: viewRow, col: viewCol }
  const piece = chessStore.board[viewRow][viewCol]
  
  // 检查是否是玩家回合
  const isPlayerTurn = chessStore.currentTurn === chessStore.playerColor
  
  // 如果不是玩家回合，触发抖动提示
  if (!isPlayerTurn) {
    triggerShake(viewRow, viewCol)
    return
  }
  
  // 如果已选择棋子
  if (selectedViewPos.value) {
    // 检查是否点击有效移动位置
    const isValidMove = validViewMoves.value.some(
      move => move.row === viewRow && move.col === viewCol
    )
    
    if (isValidMove) {
      // 移动棋子（传入视图坐标，内部会自动转换）
      const moved = chessStore.movePiece(selectedViewPos.value, viewPos)
      if (moved) {
        selectedViewPos.value = null
        validViewMoves.value = []
      } else {
        // 走出送将着法时保留选中状态，并抖动提醒
        triggerSelectedPieceShake()
      }
    } else if (piece && piece.color === chessStore.playerColor) {
      // 选择玩家其他棋子
      selectedViewPos.value = viewPos
      validViewMoves.value = chessStore.getValidMoves(piece)
    } else {
      // 点击无效位置，让选中的棋子抖动
      triggerSelectedPieceShake()
    }
  } else if (piece && piece.color === chessStore.playerColor) {
    // 选择玩家棋子
    selectedViewPos.value = viewPos
    validViewMoves.value = chessStore.getValidMoves(piece)
  } else {
    // 点击空白处或对方棋子
    if (piece) {
      triggerShake(piece.position.row, piece.position.col)
    }
  }
}

// 触发抖动动画
function triggerShake(row: number, col: number) {
  shakePosition.value = { row, col }
  isShaking.value = true
  setTimeout(() => {
    isShaking.value = false
    shakePosition.value = null
  }, 300)
}

function triggerSelectedPieceShake() {
  isSelectedPieceShaking.value = true
  setTimeout(() => {
    isSelectedPieceShaking.value = false
  }, 300)
}

function isShakingPosition(row: number, col: number): boolean {
  return isShaking.value && shakePosition.value?.row === row && shakePosition.value?.col === col
}

function isSelectedPieceShakingNow(): boolean {
  return isSelectedPieceShaking.value
}

// 检查位置是否被选中（视图坐标）
function isSelected(row: number, col: number): boolean {
  return selectedViewPos.value?.row === row && selectedViewPos.value?.col === col
}

function isValidMoveTarget(row: number, col: number): boolean {
  return validViewMoves.value.some(move => move.row === row && move.col === col)
}

function isCaptureTarget(piece: Piece): boolean {
  return isValidMoveTarget(piece.position.row, piece.position.col) && !isSelected(piece.position.row, piece.position.col)
}

// 检查是否是最后移动的棋子（使用视图坐标）
function isLastMovedPiece(piece: Piece): boolean {
  if (!chessStore.lastMove) return false
  return piece.position.row === chessStore.lastMove.to.row && 
         piece.position.col === chessStore.lastMove.to.col
}

// 获取棋子位置样式（视图坐标直接映射）
function getPieceStyle(piece: Piece | null) {
  if (!piece) return {}
  const isRed = piece.color === 'red'
  return {
    position: 'absolute' as const,
    left: `${piece.position.col * 56 + 18 - 25}px`,
    top: `${piece.position.row * 56 + 18 - 25}px`,
    width: '50px',
    height: '50px',
    borderRadius: '50%',
    background: isRed
      ? 'radial-gradient(circle at 32% 28%, #fffdf8 0%, #fff3ea 18%, #f4dbcc 48%, #dfb49c 72%, #bb7e67 100%)'
      : 'radial-gradient(circle at 32% 28%, #fffefc 0%, #f4eee6 20%, #dfd2c2 50%, #baa48c 74%, #876f58 100%)',
    border: isRed ? '2px solid #8c2a1d' : '2px solid #403225',
    display: 'flex',
    alignItems: 'center',
    justifyContent: 'center',
    fontSize: '24px',
    fontWeight: 'bold',
    color: isRed ? '#a11d16' : '#2f241b',
    cursor: 'pointer',
    boxShadow: isRed
      ? '0 7px 12px rgba(65, 32, 14, 0.3), inset 0 2px 3px rgba(255, 255, 255, 0.9), inset 0 -4px 8px rgba(132, 60, 33, 0.28)'
      : '0 7px 12px rgba(65, 32, 14, 0.28), inset 0 2px 3px rgba(255, 255, 255, 0.82), inset 0 -4px 8px rgba(70, 48, 28, 0.24)',
    transition: 'all 0.2s',
    zIndex: 25,
    userSelect: 'none' as const,
    overflow: 'hidden' as const,
    textShadow: isRed
      ? '0 1px 0 rgba(255, 243, 236, 0.95), 0 0 8px rgba(161, 29, 22, 0.18)'
      : '0 1px 0 rgba(255, 248, 238, 0.92), 0 0 8px rgba(47, 36, 27, 0.12)'
  }
}

function getSelectedPieceStyle(piece: Piece | null) {
  const baseStyle = getPieceStyle(piece)
  return {
    ...baseStyle,
    boxShadow: '0 0 0 4px rgba(79, 70, 229, 0.5), 0 4px 6px rgba(0, 0, 0, 0.1)',
    transform: 'scale(1.05)',
    zIndex: 30
  }
}

function getLastMovedStyle(piece: Piece | null) {
  const baseStyle = getPieceStyle(piece)
  return {
    ...baseStyle,
    boxShadow: '0 0 0 5px rgba(34, 197, 94, 0.6), 0 4px 8px rgba(0, 0, 0, 0.2)',
    transform: 'scale(1.08)',
    zIndex: 30
  }
}

function getPieceDisplayStyle(piece: Piece) {
  if (isSelected(piece.position.row, piece.position.col)) {
    return getSelectedPieceStyle(piece)
  } else if (isCaptureTarget(piece)) {
    const baseStyle = getPieceStyle(piece)
    return {
      ...baseStyle,
      boxShadow: '0 0 0 4px rgba(220, 38, 38, 0.42), 0 8px 16px rgba(78, 18, 18, 0.28)',
      transform: 'scale(1.08)',
      zIndex: 30
    }
  } else if (isLastMovedPiece(piece)) {
    return getLastMovedStyle(piece)
  } else {
    return getPieceStyle(piece)
  }
}

// 获取有效移动位置样式
function getValidMoveStyle(move: Position) {
  return {
    position: 'absolute' as const,
    left: `${move.col * 56 + 18 - 10}px`,
    top: `${move.row * 56 + 18 - 10}px`,
    width: '20px',
    height: '20px',
    borderRadius: '50%',
    background: 'rgba(79, 70, 229, 0.3)',
    border: '2px solid rgba(79, 70, 229, 0.5)',
    zIndex: 5
  }
}

function triggerLandingEffect(position: Position, isCapture: boolean) {
  landingEffect.value = { ...position }
  if (landingEffectTimer !== null) {
    clearTimeout(landingEffectTimer)
  }
  landingEffectTimer = window.setTimeout(() => {
    landingEffect.value = null
    landingEffectTimer = null
  }, 420)

  if (!isCapture) {
    return
  }

  captureEffect.value = { ...position }
  if (captureEffectTimer !== null) {
    clearTimeout(captureEffectTimer)
  }
  captureEffectTimer = window.setTimeout(() => {
    captureEffect.value = null
    captureEffectTimer = null
  }, 520)
}

// 监听回合变化，检查是否轮到AI
watch(() => chessStore.currentTurn, () => {
  checkAiMove()
})

// 监听玩家颜色变化，清除选择状态
watch(() => chessStore.playerColor, () => {
  selectedViewPos.value = null
  validViewMoves.value = []
})

watch(
  () => chessStore.lastMove,
  (move) => {
    if (!move) {
      return
    }
    triggerLandingEffect(move.to, Boolean(move.captured))
  }
)

onMounted(() => {
  checkAiMove()
})

onUnmounted(() => {
  if (landingEffectTimer !== null) {
    clearTimeout(landingEffectTimer)
  }
  if (captureEffectTimer !== null) {
    clearTimeout(captureEffectTimer)
  }
})

function checkAiMove() {
  const { currentTurn, aiColor, isGameOver, isAiThinking } = chessStore
  if (currentTurn === aiColor && !isGameOver && !isAiThinking) {
    chessStore.makeAiMove()
  }
}
</script>

<template>
  <div class="board-wrapper" :style="boardWrapperStyle">
    <div class="axis-labels axis-top">
      <span
        v-for="(label, index) in horizontalAxisLabels"
        :key="`axis-top-${label}`"
        class="axis-label axis-label-horizontal"
        :style="{ left: `${index * 56 + 32}px` }"
      >
        {{ label }}
      </span>
    </div>

    <div class="axis-labels axis-bottom">
      <span
        v-for="(label, index) in horizontalAxisLabels"
        :key="`axis-bottom-${label}`"
        class="axis-label axis-label-horizontal"
        :style="{ left: `${index * 56 + 32}px` }"
      >
        {{ label }}
      </span>
    </div>

    <div class="axis-labels axis-left">
      <span
        v-for="(label, index) in verticalAxisLabels"
        :key="`axis-left-${label}`"
        class="axis-label axis-label-vertical"
        :style="{ top: `${index * 56 + 32}px` }"
      >
        {{ label }}
      </span>
    </div>

    <div class="axis-labels axis-right">
      <span
        v-for="(label, index) in verticalAxisLabels"
        :key="`axis-right-${label}`"
        class="axis-label axis-label-vertical"
        :style="{ top: `${index * 56 + 32}px` }"
      >
        {{ label }}
      </span>
    </div>

    <div class="chess-board" :style="boardStyle">
      <!-- 楚河汉界 -->
      <div class="river-container">
        <span class="river-text">楚 河</span>
        <span class="river-text">汉 界</span>
      </div>
      
      <!-- 棋盘网格 -->
      <svg class="grid-svg" width="484" height="540">
        <line 
          v-for="(line, index) in gridLines"
          :key="index"
          v-bind="line.type === 'horizontal' ? { x1: line.x1, y1: line.y, x2: line.x2, y2: line.y } :
                  line.type === 'vertical' ? { x1: line.x, y1: line.y1, x2: line.x, y2: line.y2 } :
                  { x1: line.x1, y1: line.y1, x2: line.x2, y2: line.y2 }"
          stroke="#8B4513"
          stroke-width="2"
        />
      </svg>
      
      <!-- 有效移动位置指示器 -->
      <div 
        v-for="move in validViewMoves.filter(move => !chessStore.board[move.row][move.col])"
        :key="`move-${move.row}-${move.col}`"
        :style="getValidMoveStyle(move)"
        class="valid-move-indicator"
      />
      
      <!-- 最后一步移动路径标记 -->
      <template v-if="chessStore.lastMove">
        <!-- 起点光圈 -->
        <div 
          class="move-marker from-marker"
          :style="{
            position: 'absolute',
            left: `${chessStore.lastMove.from.col * 56 + 18 - 18}px`,
            top: `${chessStore.lastMove.from.row * 56 + 18 - 18}px`,
            width: '36px',
            height: '36px',
            zIndex: 4
          }"
        />
        <!-- 终点光圈 -->
        <div 
          class="move-marker to-marker"
          :style="{
            position: 'absolute',
            left: `${chessStore.lastMove.to.col * 56 + 18 - 24}px`,
            top: `${chessStore.lastMove.to.row * 56 + 18 - 24}px`,
            width: '48px',
            height: '48px',
            zIndex: 4
          }"
        />
      </template>

      <div
        v-if="landingEffect"
        class="impact-effect landing-effect"
        :style="{
          left: `${landingEffect.col * 56 + 18 - 30}px`,
          top: `${landingEffect.row * 56 + 18 - 30}px`
        }"
      />

      <div
        v-if="captureEffect"
        class="impact-effect capture-effect"
        :style="{
          left: `${captureEffect.col * 56 + 18 - 40}px`,
          top: `${captureEffect.row * 56 + 18 - 40}px`
        }"
      >
        <span class="capture-spark spark-a"></span>
        <span class="capture-spark spark-b"></span>
        <span class="capture-spark spark-c"></span>
        <span class="capture-spark spark-d"></span>
      </div>
      
      <!-- 棋子 -->
      <div
        v-for="piece in viewPieces"
        :key="`piece-${piece.position.row}-${piece.position.col}`"
        :style="getPieceDisplayStyle(piece)"
        :class="['piece', { 'last-moved': isLastMovedPiece(piece), 'capture-target': isCaptureTarget(piece), shake: isShakingPosition(piece.position.row, piece.position.col) || (isSelected(piece.position.row, piece.position.col) && isSelectedPieceShakingNow()) }]"
        @click="handleCellClick(piece.position.row, piece.position.col)"
      >
        <span class="piece-text">{{ getPieceText(piece) }}</span>
      </div>
      
      <!-- 点击区域（用于移动和选择） -->
      <div 
        v-for="row in 10"
        :key="`click-row-${row-1}`"
      >
        <div
          v-for="col in 9"
          :key="`click-${row-1}-${col-1}`"
          class="click-cell"
          :style="{
            position: 'absolute',
            left: `${(col-1) * 56 + 18 - 30}px`,
            top: `${(row-1) * 56 + 18 - 30}px`,
            width: '60px',
            height: '60px',
            cursor: 'pointer',
            zIndex: 20
          }"
          @click="handleCellClick(row-1, col-1)"
        />
      </div>
    </div>
  </div>
</template>

<style scoped>
.board-wrapper {
  position: relative;
  margin: 0 auto;
}

.chess-board {
  position: relative;
  margin: 32px;
}

.axis-labels {
  position: absolute;
  color: rgba(96, 50, 18, 0.86);
  font-weight: 700;
  letter-spacing: 0.06em;
  pointer-events: none;
  user-select: none;
  z-index: 2;
  text-shadow: 0 1px 0 rgba(255, 244, 219, 0.65);
}

.axis-top,
.axis-bottom {
  left: 0;
  width: 548px;
  height: 24px;
}

.axis-top {
  top: 4px;
}

.axis-bottom {
  bottom: 4px;
}

.axis-left,
.axis-right {
  top: 0;
  width: 24px;
  height: 604px;
}

.axis-left {
  left: 4px;
}

.axis-right {
  right: 4px;
}

.axis-label {
  position: absolute;
  display: flex;
  align-items: center;
  justify-content: center;
  font-family: 'Noto Serif SC', 'Source Han Serif SC', serif;
  font-size: 16px;
  line-height: 1;
}

.axis-label-horizontal {
  width: 56px;
  transform: translateX(-50%);
}

.axis-label-vertical {
  width: 24px;
  height: 56px;
  transform: translateY(-50%);
}

.chess-board::before {
  content: '';
  position: absolute;
  inset: 0;
  border-radius: 14px;
  background:
    linear-gradient(115deg, rgba(255, 243, 214, 0.22), transparent 34%, rgba(118, 68, 26, 0.1) 68%, transparent 100%),
    repeating-linear-gradient(18deg, rgba(128, 78, 36, 0.07) 0 2px, rgba(241, 207, 164, 0.05) 2px 5px, transparent 5px 10px);
  pointer-events: none;
  z-index: 0;
}

.chess-board::after {
  content: '';
  position: absolute;
  inset: 10px;
  border: 1px solid rgba(122, 73, 31, 0.18);
  border-radius: 10px;
  box-shadow: inset 0 0 0 1px rgba(255, 236, 201, 0.24);
  pointer-events: none;
  z-index: 0;
}

.grid-svg {
  position: absolute;
  top: 0;
  left: 0;
  pointer-events: none;
  z-index: 1;
}

.river-container {
  position: absolute;
  left: 50%;
  top: 270px;
  transform: translate(-50%, -50%);
  display: flex;
  justify-content: space-between;
  width: 350px;
  pointer-events: none;
  z-index: 2;
}

.river-text {
  font-size: 22px;
  font-weight: bold;
  letter-spacing: 6px;
  color: #7a4521;
  text-shadow: 0 1px 0 rgba(255, 236, 201, 0.45);
}

.piece {
  box-shadow: 0 7px 12px rgba(0, 0, 0, 0.18);
}

.piece::before {
  content: '';
  position: absolute;
  inset: 3px;
  border-radius: 50%;
  border: 1.6px solid rgba(112, 62, 26, 0.45);
  box-shadow: inset 0 1px 1px rgba(255, 248, 236, 0.75), inset 0 -2px 4px rgba(100, 59, 26, 0.16);
}

.piece::after {
  content: '';
  position: absolute;
  inset: 6px;
  border-radius: 50%;
  background: radial-gradient(circle at 32% 26%, rgba(255, 255, 255, 0.78), rgba(255, 255, 255, 0.12) 34%, transparent 52%),
    radial-gradient(circle at 50% 72%, rgba(99, 61, 27, 0.12), transparent 62%);
  box-shadow: inset 0 0 0 1px rgba(255, 245, 231, 0.4);
}

.piece-text {
  position: relative;
  z-index: 1;
  font-family: 'STKaiti', 'KaiTi', 'Noto Serif SC', serif;
  transform: translateY(-0.5px);
  letter-spacing: 1px;
}

.piece:hover {
  transform: scale(1.06) translateY(-1px);
  box-shadow: 0 10px 16px rgba(0, 0, 0, 0.22);
}

/* 最后移动的棋子动画 */
.piece.last-moved {
  animation: lastMovedPulse 2s ease-in-out infinite;
}

.piece.capture-target::before {
  border-color: rgba(185, 28, 28, 0.82);
  box-shadow: inset 0 0 0 1px rgba(255, 229, 229, 0.76), 0 0 12px rgba(220, 38, 38, 0.26);
}

.piece.capture-target::after {
  background:
    radial-gradient(circle at 32% 26%, rgba(255, 255, 255, 0.72), rgba(255, 255, 255, 0.1) 34%, transparent 52%),
    radial-gradient(circle at 50% 72%, rgba(127, 29, 29, 0.16), transparent 62%);
}

@keyframes lastMovedPulse {
  0%, 100% {
    box-shadow: 0 0 0 5px rgba(34, 197, 94, 0.4), 0 4px 8px rgba(0, 0, 0, 0.2);
  }
  50% {
    box-shadow: 0 0 0 8px rgba(34, 197, 94, 0.2), 0 6px 12px rgba(0, 0, 0, 0.3);
  }
}

.valid-move-indicator {
  pointer-events: none;
}

.impact-effect {
  position: absolute;
  pointer-events: none;
  z-index: 12;
}

.landing-effect {
  width: 60px;
  height: 60px;
  border-radius: 50%;
  border: 2px solid rgba(21, 128, 61, 0.55);
  background: radial-gradient(circle, rgba(187, 247, 208, 0.32) 0%, rgba(34, 197, 94, 0.18) 38%, transparent 72%);
  box-shadow: 0 0 20px rgba(34, 197, 94, 0.24);
  animation: landingPulse 0.42s ease-out forwards;
}

.capture-effect {
  width: 80px;
  height: 80px;
  border-radius: 50%;
  background: radial-gradient(circle, rgba(254, 226, 226, 0.68) 0%, rgba(248, 113, 113, 0.34) 32%, rgba(220, 38, 38, 0.14) 55%, transparent 74%);
  box-shadow: 0 0 24px rgba(220, 38, 38, 0.3);
  animation: captureFlash 0.52s ease-out forwards;
}

.capture-spark {
  position: absolute;
  left: 50%;
  top: 50%;
  width: 4px;
  height: 24px;
  margin-left: -2px;
  margin-top: -12px;
  border-radius: 999px;
  background: linear-gradient(180deg, rgba(255, 251, 235, 0.96) 0%, rgba(248, 113, 113, 0.88) 55%, rgba(185, 28, 28, 0) 100%);
  animation: sparkBurst 0.52s ease-out forwards;
  transform-origin: center center;
  --spark-rotate: 0deg;
}

.spark-a {
  --spark-rotate: 0deg;
}

.spark-b {
  --spark-rotate: 45deg;
}

.spark-c {
  --spark-rotate: 90deg;
}

.spark-d {
  --spark-rotate: 135deg;
}

/* 移动标记动画 */
.move-marker {
  border-radius: 999px;
  animation: markerPulse 1.5s ease-in-out infinite;
}

.from-marker {
  border: 1.5px solid rgba(34, 197, 94, 0.58);
  background: radial-gradient(circle, rgba(187, 247, 208, 0.24) 0%, rgba(34, 197, 94, 0.1) 45%, transparent 74%);
  box-shadow: 0 0 0 1px rgba(236, 253, 245, 0.5) inset, 0 0 14px rgba(34, 197, 94, 0.18);
}

.to-marker {
  border: 2px solid rgba(239, 68, 68, 0.58);
  background: radial-gradient(circle, rgba(254, 226, 226, 0.18) 0%, rgba(239, 68, 68, 0.12) 38%, transparent 72%);
  box-shadow: 0 0 0 1px rgba(255, 241, 242, 0.56) inset, 0 0 18px rgba(239, 68, 68, 0.2);
}

@keyframes markerPulse {
  0%, 100% {
    opacity: 0.7;
    transform: scale(1);
  }
  50% {
    opacity: 1;
    transform: scale(1.05);
  }
}

@keyframes landingPulse {
  0% {
    opacity: 0.88;
    transform: scale(0.45);
  }
  70% {
    opacity: 0.56;
    transform: scale(1.18);
  }
  100% {
    opacity: 0;
    transform: scale(1.32);
  }
}

@keyframes captureFlash {
  0% {
    opacity: 0.96;
    transform: scale(0.38);
  }
  35% {
    opacity: 0.9;
    transform: scale(1.04);
  }
  100% {
    opacity: 0;
    transform: scale(1.4);
  }
}

@keyframes sparkBurst {
  0% {
    opacity: 0.96;
    transform: rotate(var(--spark-rotate)) translateY(0) scaleY(0.6);
  }
  100% {
    opacity: 0;
    transform: rotate(var(--spark-rotate)) translateY(-22px) scaleY(1.2);
  }
}

/* 抖动动画 */
@keyframes shake {
  0%, 100% { transform: translate(0, 0); }
  10% { transform: translate(-2px, 0); }
  20% { transform: translate(2px, 0); }
  30% { transform: translate(-2px, 0); }
  40% { transform: translate(2px, 0); }
  50% { transform: translate(-1px, 0); }
  60% { transform: translate(1px, 0); }
  70% { transform: translate(-1px, 0); }
  80% { transform: translate(1px, 0); }
  90% { transform: translate(0, 0); }
}

.piece.shake {
  animation: shake 0.4s ease-in-out;
}
</style>
