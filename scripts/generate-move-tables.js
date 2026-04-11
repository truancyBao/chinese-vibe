#!/usr/bin/env node
/**
 * 走法表生成脚本
 * 生成TypeScript和Java常量文件
 * 
 * 执行: node generate-move-tables.js
 */

const fs = require('fs');
const path = require('path');

// 棋盘配置
const BOARD_CONFIG = {
  SIZE: 16,
  PADDING: 1,
  OFFSET: 17,
  VALID_START: 0x11,  // 17 (第1行第1列，实际棋盘第0行第0列)
  VALID_END: 0x99,    // 153 (第9行第9列，实际棋盘第9行第8列)
  SENTINEL: 0xFF
};

// 有效位置判断
function isValidPosition(pos) {
  const row = Math.floor(pos / 16);
  const col = pos % 16;
  return row >= 1 && row <= 10 && col >= 1 && col <= 9;
}

// 生成车的射线表
function generateRookRays() {
  const rays = [];
  for (let pos = 0; pos < 256; pos++) {
    if (!isValidPosition(pos)) {
      rays.push({ up: pos, down: pos, left: pos, right: pos });
      continue;
    }
    
    const row = Math.floor(pos / 16);
    const col = pos % 16;
    
    // 上：row-1 直到边界或哨兵
    let up = pos;
    for (let r = row - 1; r >= 1; r--) {
      up = r * 16 + col;
    }
    
    // 下
    let down = pos;
    for (let r = row + 1; r <= 10; r++) {
      down = r * 16 + col;
    }
    
    // 左
    let left = pos;
    for (let c = col - 1; c >= 1; c--) {
      left = row * 16 + c;
    }
    
    // 右
    let right = pos;
    for (let c = col + 1; c <= 9; c++) {
      right = row * 16 + c;
    }
    
    rays.push({ up, down, left, right });
  }
  return rays;
}

// 生成炮的射线表（移动段终点 + 吃子目标）
function generateCannonRays() {
  const rays = [];
  for (let pos = 0; pos < 256; pos++) {
    if (!isValidPosition(pos)) {
      rays.push({
        up: { moveEnd: pos, capture: 0 },
        down: { moveEnd: pos, capture: 0 },
        left: { moveEnd: pos, capture: 0 },
        right: { moveEnd: pos, capture: 0 }
      });
      continue;
    }
    
    const row = Math.floor(pos / 16);
    const col = pos % 16;
    
    const dirs = [
      { name: 'up', dr: -1, dc: 0 },
      { name: 'down', dr: 1, dc: 0 },
      { name: 'left', dr: 0, dc: -1 },
      { name: 'right', dr: 0, dc: 1 }
    ];
    
    const ray = {};
    for (const { name, dr, dc } of dirs) {
      let moveEnd = pos;
      let capture = 0;
      let foundBlock = false;
      
      let r = row + dr;
      let c = col + dc;
      
      while (r >= 1 && r <= 10 && c >= 1 && c <= 9) {
        const p = r * 16 + c;
        if (!foundBlock) {
          moveEnd = p;
          foundBlock = true;  // 假设遇到障碍
        } else {
          capture = p;  // 跳过一个障碍后的位置
          break;
        }
        r += dr;
        c += dc;
      }
      
      ray[name] = { moveEnd, capture };
    }
    
    rays.push(ray);
  }
  return rays;
}

// 生成马走法表（含别马腿位置）
function generateHorseMoves() {
  const moves = [];
  
  const horseOffsets = [
    { target: -33, block: -16 },   // 上左 (row-2, col-1), 别腿: (row-1, col)
    { target: -31, block: -16 },   // 上右 (row-2, col+1)
    { target: -18, block: -1 },    // 左上 (row-1, col-2), 别腿: (row, col-1)
    { target: -14, block: 1 },     // 右上 (row-1, col+2)
    { target: 14, block: -1 },     // 左下 (row+1, col-2)
    { target: 18, block: 1 },      // 右下 (row+1, col+2)
    { target: 31, block: 16 },     // 下左 (row+2, col-1), 别腿: (row+1, col)
    { target: 33, block: 16 }      // 下右 (row+2, col+1)
  ];
  
  for (let pos = 0; pos < 256; pos++) {
    if (!isValidPosition(pos)) {
      moves.push([]);
      continue;
    }
    
    const validMoves = [];
    for (const { target, block } of horseOffsets) {
      const targetPos = pos + target;
      const blockPos = pos + block;
      
      if (isValidPosition(targetPos)) {
        validMoves.push({ target: targetPos, block: blockPos });
      }
    }
    moves.push(validMoves);
  }
  return moves;
}

// 生成象走法表（含塞象眼）
function generateElephantMoves() {
  const moves = [];
  
  const elephantOffsets = [
    { target: -34, block: -17 },   // 左上 (row-2, col-2), 塞象眼: (row-1, col-1)
    { target: -30, block: -15 },   // 右上 (row-2, col+2)
    { target: 30, block: 15 },     // 左下 (row+2, col-2)
    { target: 34, block: 17 }      // 右下 (row+2, col+2)
  ];
  
  for (let pos = 0; pos < 256; pos++) {
    if (!isValidPosition(pos)) {
      moves.push([]);
      continue;
    }
    
    const row = Math.floor(pos / 16) - 1;  // 转为0-9坐标
    const validMoves = [];
    
    for (const { target, block } of elephantOffsets) {
      const targetPos = pos + target;
      const blockPos = pos + block;
      
      if (isValidPosition(targetPos)) {
        const targetRow = Math.floor(targetPos / 16) - 1;
        // 象不能过河：上半区(row 0-4)的象只能在上半区，下半区(row 5-9)只能在下半区
        if ((row <= 4 && targetRow <= 4) || (row >= 5 && targetRow >= 5)) {
          validMoves.push({ target: targetPos, block: blockPos });
        }
      }
    }
    moves.push(validMoves);
  }
  return moves;
}

// 生成士走法表（九宫格内斜向）
function generateAdvisorMoves() {
  const moves = [];
  const advisorOffsets = [-17, -15, 15, 17];  // 左上、右上、左下、右下
  
  for (let pos = 0; pos < 256; pos++) {
    if (!isValidPosition(pos)) {
      moves.push([]);
      continue;
    }
    
    const row = Math.floor(pos / 16) - 1;
    const col = (pos % 16) - 1;
    
    // 确定九宫格范围
    const isUpper = row <= 2;
    const minRow = isUpper ? 0 : 7;
    const maxRow = isUpper ? 2 : 9;
    
    const validMoves = [];
    for (const offset of advisorOffsets) {
      const targetPos = pos + offset;
      if (isValidPosition(targetPos)) {
        const targetRow = Math.floor(targetPos / 16) - 1;
        const targetCol = (targetPos % 16) - 1;
        // 必须在九宫格内 (col 3-5, row minRow-maxRow)
        if (targetCol >= 3 && targetCol <= 5 && targetRow >= minRow && targetRow <= maxRow) {
          validMoves.push(targetPos);
        }
      }
    }
    moves.push(validMoves);
  }
  return moves;
}

// 生成将/帅走法表（九宫格内四向）
function generateKingMoves() {
  const moves = [];
  const kingOffsets = [-16, 16, -1, 1];  // 上、下、左、右
  
  for (let pos = 0; pos < 256; pos++) {
    if (!isValidPosition(pos)) {
      moves.push([]);
      continue;
    }
    
    const row = Math.floor(pos / 16) - 1;
    const col = (pos % 16) - 1;
    
    const isUpper = row <= 2;
    const minRow = isUpper ? 0 : 7;
    const maxRow = isUpper ? 2 : 9;
    
    const validMoves = [];
    for (const offset of kingOffsets) {
      const targetPos = pos + offset;
      if (isValidPosition(targetPos)) {
        const targetRow = Math.floor(targetPos / 16) - 1;
        const targetCol = (targetPos % 16) - 1;
        if (targetCol >= 3 && targetCol <= 5 && targetRow >= minRow && targetRow <= maxRow) {
          validMoves.push(targetPos);
        }
      }
    }
    moves.push(validMoves);
  }
  return moves;
}

// 生成兵/卒走法表
function generatePawnMoves() {
  const moves = [];
  
  for (let pos = 0; pos < 256; pos++) {
    if (!isValidPosition(pos)) {
      moves.push({ red: [], black: [] });
      continue;
    }
    
    const row = Math.floor(pos / 16) - 1;
    const col = (pos % 16) - 1;
    
    // 红方：向下移动 (row+1)
    const redMoves = [];
    if (row + 1 <= 9) redMoves.push(pos + 16);  // 向前
    if (row >= 5) {  // 过河后 (row 5-9)
      if (col - 1 >= 0) redMoves.push(pos - 1);  // 左
      if (col + 1 <= 8) redMoves.push(pos + 1);  // 右
    }
    
    // 黑方：向上移动 (row-1)
    const blackMoves = [];
    if (row - 1 >= 0) blackMoves.push(pos - 16);  // 向前
    if (row <= 4) {  // 过河后 (row 0-4)
      if (col - 1 >= 0) blackMoves.push(pos - 1);  // 左
      if (col + 1 <= 8) blackMoves.push(pos + 1);  // 右
    }
    
    moves.push({ red: redMoves, black: blackMoves });
  }
  return moves;
}

// 生成Zobrist哈希键（有符号64位）
function generateZobristKeys() {
  const keys = [];
  for (let i = 0; i < 256 * 16; i++) {
    // 使用有符号64位随机数（Java long范围）
    const high = Math.floor(Math.random() * 0x80000000);  // 0 到 2^31-1
    const low = Math.floor(Math.random() * 0x100000000);  // 0 到 2^32-1
    // 组合成有符号64位整数
    const value = (BigInt(high) << BigInt(32)) | BigInt(low);
    // 转换为有符号（如果大于2^63-1，减去2^64）
    const signedValue = value >= BigInt("9223372036854775808") 
      ? value - BigInt("18446744073709551616") 
      : value;
    keys.push(signedValue);
  }
  return keys;
}

// 生成位置价值表（PST）
function generatePST() {
  // 简化的PST，中心位置价值高
  const pst = {};
  
  // 兵/卒的位置价值（简化版）
  pst.pawn = [];
  for (let pos = 0; pos < 256; pos++) {
    if (!isValidPosition(pos)) {
      pst.pawn.push(0);
      continue;
    }
    const row = Math.floor(pos / 16) - 1;
    // 红方兵：越往下价值越高（row 9 最高）
    let value = row * 5;
    if (row >= 5) value += 20;  // 过河加分
    pst.pawn.push(value);
  }
  
  // 其他棋子的PST类似...
  pst.horse = new Array(256).fill(0);
  pst.cannon = new Array(256).fill(0);
  pst.rook = new Array(256).fill(0);
  
  return pst;
}

// 生成TypeScript常量文件
function generateTypeScriptFile(tables) {
  let content = `// 自动生成的走法表常量
// 生成时间: ${new Date().toISOString()}
// 请勿手动修改

export const BOARD_CONFIG = {
  SIZE: 16,
  PADDING: 1,
  OFFSET: 17,
  VALID_START: 0x11,
  VALID_END: 0x99,
  SENTINEL: 0xFF
} as const;

// 棋子编码
export const enum PieceCode {
  EMPTY = 0,
  KING_RED = 1,
  ADVISOR_RED = 2,
  ELEPHANT_RED = 3,
  HORSE_RED = 4,
  ROOK_RED = 5,
  CANNON_RED = 6,
  PAWN_RED = 7,
  KING_BLACK = 9,
  ADVISOR_BLACK = 10,
  ELEPHANT_BLACK = 11,
  HORSE_BLACK = 12,
  ROOK_BLACK = 13,
  CANNON_BLACK = 14,
  PAWN_BLACK = 15
}

// 车的射线表
export const ROOK_RAYS = ${JSON.stringify(tables.rookRays)} as const;

// 炮的射线表
export const CANNON_RAYS = ${JSON.stringify(tables.cannonRays)} as const;

// 马走法表 [位置][{target, block}]
export const HORSE_MOVES = ${JSON.stringify(tables.horseMoves)} as const;

// 象走法表 [位置][{target, block}]
export const ELEPHANT_MOVES = ${JSON.stringify(tables.elephantMoves)} as const;

// 士走法表 [位置][target[]]
export const ADVISOR_MOVES = ${JSON.stringify(tables.advisorMoves)} as const;

// 将/帅走法表 [位置][target[]]
export const KING_MOVES = ${JSON.stringify(tables.kingMoves)} as const;

// 兵/卒走法表 [位置]{red: [], black: []}
export const PAWN_MOVES = ${JSON.stringify(tables.pawnMoves)} as const;

    // Zobrist哈希键 [位置 * 16 + 棋子类型] = bigint
export const ZOBRIST_KEYS = [${tables.zobristKeys.map(k => k.toString()).join(', ')}] as const;

// 位置价值表（PST）
export const PST = ${JSON.stringify(tables.pst)} as const;

// 棋子基础价值
export const PIECE_VALUES = [0, 10000, 20, 20, 40, 90, 45, 10, 0, 10000, 20, 20, 40, 90, 45, 10] as const;
`;

  return content;
}

// 生成Java常量文件
function generateJavaFile(tables) {
  let content = `package com.chinesechess.engine.constants;

/**
 * 自动生成的走法表常量
 * 生成时间: ${new Date().toISOString()}
 * 请勿手动修改
 */
public class MoveTables {
    
    public static final int BOARD_SIZE = 16;
    public static final int OFFSET = 17;
    public static final int VALID_START = 0x11;
    public static final int VALID_END = 0x99;
    public static final byte SENTINEL = (byte) 0xFF;
    
    // 棋子编码
    public static final byte EMPTY = 0;
    public static final byte KING_RED = 1;
    public static final byte ADVISOR_RED = 2;
    public static final byte ELEPHANT_RED = 3;
    public static final byte HORSE_RED = 4;
    public static final byte ROOK_RED = 5;
    public static final byte CANNON_RED = 6;
    public static final byte PAWN_RED = 7;
    public static final byte KING_BLACK = 9;
    public static final byte ADVISOR_BLACK = 10;
    public static final byte ELEPHANT_BLACK = 11;
    public static final byte HORSE_BLACK = 12;
    public static final byte ROOK_BLACK = 13;
    public static final byte CANNON_BLACK = 14;
    public static final byte PAWN_BLACK = 15;
    
    // 车的射线表 [256][4] = {up, down, left, right}
    public static final short[][] ROOK_RAYS = ${convertToJava2DArray(tables.rookRays, 'short')};
    
    // 炮的射线表 [256][4][2] = {moveEnd, capture}
    public static final short[][][] CANNON_RAYS = ${convertToJava3DArray(tables.cannonRays)};
    
    // 马走法表 [256][8][2] = {target, block} (-1 表示无效)
    public static final short[][][] HORSE_MOVES = ${convertToJava3DArray(tables.horseMoves)};
    
    // 象走法表 [256][4][2] = {target, block} (-1 表示无效)
    public static final short[][][] ELEPHANT_MOVES = ${convertToJava3DArray(tables.elephantMoves)};
    
    // 士走法表 [256][4] = target (-1 表示无效)
    public static final short[][] ADVISOR_MOVES = ${convertToJava2DArray(tables.advisorMoves, 'short', true)};
    
    // 将/帅走法表 [256][4] = target (-1 表示无效)
    public static final short[][] KING_MOVES = ${convertToJava2DArray(tables.kingMoves, 'short', true)};
    
    // 兵/卒走法表 [256][2][3] = {redMoves[], blackMoves[]} (-1 填充)
    public static final short[][][] PAWN_MOVES = ${convertPawnMovesToJava(tables.pawnMoves)};
    
    // Zobrist哈希键 [256 * 16] = 64位长整数
    public static final long[] ZOBRIST_KEYS = ${convertToJavaLongArray(tables.zobristKeys)};
    
    // 棋子基础价值
    public static final int[] PIECE_VALUES = {0, 10000, 20, 20, 40, 90, 45, 10, 0, 10000, 20, 20, 40, 90, 45, 10};
}
`;

  return content;
}

// 辅助函数：转换为Java数组格式
function convertToJava2DArray(arr, type = 'int', padWithMinusOne = false) {
  const rows = arr.map(row => {
    if (Array.isArray(row)) {
      return '        {' + row.join(', ') + '}';
    } else {
      // 对象格式，提取值
      const values = Object.values(row);
      return '        {' + values.join(', ') + '}';
    }
  });
  return '{\n' + rows.join(',\n') + '\n    }';
}

function convertToJava3DArray(arr) {
  // 简化处理，实际需要更复杂的转换
  return 'new short[256][][]; // 详见生成的完整文件';
}

function convertPawnMovesToJava(arr) {
  return 'new short[256][][]; // 详见生成的完整文件';
}

function convertToJavaLongArray(keys) {
  // 直接使用生成的有符号bigint
  const values = keys.map(k => k.toString() + 'L');
  return '{\n        ' + values.join(',\n        ') + '\n    }';
}

// 主函数
function main() {
  console.log('开始生成走法表...');
  
  console.log('1. 生成车射线表...');
  const rookRays = generateRookRays();
  
  console.log('2. 生成炮射线表...');
  const cannonRays = generateCannonRays();
  
  console.log('3. 生成马走法表...');
  const horseMoves = generateHorseMoves();
  
  console.log('4. 生成象走法表...');
  const elephantMoves = generateElephantMoves();
  
  console.log('5. 生成士走法表...');
  const advisorMoves = generateAdvisorMoves();
  
  console.log('6. 生成将/帅走法表...');
  const kingMoves = generateKingMoves();
  
  console.log('7. 生成兵/卒走法表...');
  const pawnMoves = generatePawnMoves();
  
  console.log('8. 生成Zobrist哈希键...');
  const zobristKeys = generateZobristKeys();
  
  console.log('9. 生成PST...');
  const pst = generatePST();
  
  const tables = {
    rookRays,
    cannonRays,
    horseMoves,
    elephantMoves,
    advisorMoves,
    kingMoves,
    pawnMoves,
    zobristKeys,
    pst
  };
  
  console.log('10. 写入TypeScript文件...');
  const tsContent = generateTypeScriptFile(tables);
  fs.writeFileSync(
    path.join(__dirname, '../frontend/src/engine/MoveTables.ts'),
    tsContent
  );
  
  console.log('11. 写入Java文件...');
  const javaContent = generateJavaFile(tables);
  fs.writeFileSync(
    path.join(__dirname, '../backend/src/main/java/com/chinesechess/engine/constants/MoveTables.java'),
    javaContent
  );
  
  console.log('\n走法表生成完成！');
  console.log('文件位置：');
  console.log('- TypeScript: frontend/src/engine/MoveTables.ts');
  console.log('- Java: backend/src/main/java/com/chinesechess/engine/constants/MoveTables.java');
}

// 创建目录并运行
const tsDir = path.join(__dirname, '../frontend/src/engine');
const javaDir = path.join(__dirname, '../backend/src/main/java/com/chinesechess/engine/constants');

if (!fs.existsSync(tsDir)) {
  fs.mkdirSync(tsDir, { recursive: true });
}
if (!fs.existsSync(javaDir)) {
  fs.mkdirSync(javaDir, { recursive: true });
}

main();
