// 前端日志工具 - 将日志发送到后端存储
const LOG_ENDPOINT = '/api/log'

interface LogEntry {
  level: 'info' | 'warn' | 'error' | 'debug'
  message: string
  timestamp: string
  data?: any
}

class Logger {
  private buffer: LogEntry[] = []
  private flushInterval: number | null = null
  private backendAvailable = true
  private consecutiveFailures = 0
  private readonly MAX_FAILURES = 3
  
  constructor() {
    // 定期刷新日志缓冲区
    this.flushInterval = window.setInterval(() => this.flush(), 5000)
  }
  
  info(message: string, data?: any) {
    this.log('info', message, data)
  }
  
  warn(message: string, data?: any) {
    this.log('warn', message, data)
  }
  
  error(message: string, data?: any) {
    this.log('error', message, data)
  }
  
  debug(message: string, data?: any) {
    this.log('debug', message, data)
  }
  
  private log(level: LogEntry['level'], message: string, data?: any) {
    const entry: LogEntry = {
      level,
      message,
      timestamp: new Date().toISOString(),
      data
    }
    
    // 添加到缓冲区
    this.buffer.push(entry)
    
    // 如果后端不可用，存储到 localStorage
    if (!this.backendAvailable) {
      this.saveToLocalStorage(entry)
    }
    
    // 如果是错误或警告，立即刷新
    if (level === 'error' || level === 'warn') {
      this.flush()
    }
  }
  
  private saveToLocalStorage(entry: LogEntry) {
    try {
      const logs = JSON.parse(localStorage.getItem('chess_logs') || '[]')
      logs.push(entry)
      // 只保留最近100条日志
      if (logs.length > 100) {
        logs.shift()
      }
      localStorage.setItem('chess_logs', JSON.stringify(logs))
    } catch (e) {
      // localStorage 失败时静默处理
    }
  }
  
  private async flush() {
    if (this.buffer.length === 0) return
    
    // 如果后端已标记为不可用且连续失败次数过多，跳过发送
    if (!this.backendAvailable && this.consecutiveFailures >= this.MAX_FAILURES) {
      // 将所有日志转移到 localStorage
      this.buffer.forEach(entry => this.saveToLocalStorage(entry))
      this.buffer = []
      return
    }
    
    const logsToSend = [...this.buffer]
    this.buffer = []
    
    try {
      const controller = new AbortController()
      const timeoutId = setTimeout(() => controller.abort(), 3000) // 3秒超时
      
      const response = await fetch(LOG_ENDPOINT, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json'
        },
        body: JSON.stringify({ logs: logsToSend }),
        signal: controller.signal
      })
      
      clearTimeout(timeoutId)
      
      if (response.ok) {
        this.backendAvailable = true
        this.consecutiveFailures = 0
      } else {
        throw new Error(`HTTP ${response.status}`)
      }
    } catch (error) {
      // 发送失败，增加失败计数
      this.consecutiveFailures++
      
      // 如果连续失败次数达到上限，标记后端为不可用
      if (this.consecutiveFailures >= this.MAX_FAILURES) {
        this.backendAvailable = false
        console.warn('[Logger] Backend unavailable, switching to localStorage mode')
      }
      
      // 将失败的日志转移到 localStorage
      logsToSend.forEach(entry => this.saveToLocalStorage(entry))
    }
  }
  
  destroy() {
    if (this.flushInterval) {
      clearInterval(this.flushInterval)
    }
    this.flush()
  }
}

export const logger = new Logger()

// 重写console方法以使用我们的日志器
const originalConsole = { ...console }

console.log = (...args: any[]) => {
  logger.info(args.map(arg => 
    typeof arg === 'object' ? JSON.stringify(arg) : String(arg)
  ).join(' '))
  originalConsole.log(...args)
}

console.warn = (...args: any[]) => {
  logger.warn(args.map(arg => 
    typeof arg === 'object' ? JSON.stringify(arg) : String(arg)
  ).join(' '))
  originalConsole.warn(...args)
}

console.error = (...args: any[]) => {
  logger.error(args.map(arg => 
    typeof arg === 'object' ? JSON.stringify(arg) : String(arg)
  ).join(' '))
  originalConsole.error(...args)
}

console.debug = (...args: any[]) => {
  logger.debug(args.map(arg => 
    typeof arg === 'object' ? JSON.stringify(arg) : String(arg)
  ).join(' '))
  originalConsole.debug(...args)
}