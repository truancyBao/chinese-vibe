// 前端日志工具 - 仅发送到后端文件日志
const LOG_ENDPOINT = '/api/log'

interface LogEntry {
  level: 'info' | 'warn' | 'error' | 'debug'
  message: string
  timestamp: string
  data?: unknown
}

const MAX_BUFFER_SIZE = 200

class Logger {
  private buffer: LogEntry[] = []
  private flushInterval: number | null = null
  private isFlushing = false

  constructor() {
    this.flushInterval = window.setInterval(() => {
      void this.flush()
    }, 5000)
  }

  info(message: string, data?: unknown) {
    this.log('info', message, data)
  }

  warn(message: string, data?: unknown) {
    this.log('warn', message, data)
  }

  error(message: string, data?: unknown) {
    this.log('error', message, data)
  }

  debug(message: string, data?: unknown) {
    this.log('debug', message, data)
  }

  private log(level: LogEntry['level'], message: string, data?: unknown) {
    this.buffer.push({
      level,
      message,
      timestamp: new Date().toISOString(),
      data
    })

    if (this.buffer.length > MAX_BUFFER_SIZE) {
      this.buffer.splice(0, this.buffer.length - MAX_BUFFER_SIZE)
    }

    if (level === 'warn' || level === 'error') {
      void this.flush()
    }
  }

  private async flush() {
    if (this.isFlushing || this.buffer.length === 0) {
      return
    }

    this.isFlushing = true
    const logsToSend = this.buffer.splice(0, this.buffer.length)

    try {
      const controller = new AbortController()
      const timeoutId = window.setTimeout(() => controller.abort(), 3000)

      const response = await fetch(LOG_ENDPOINT, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json'
        },
        body: JSON.stringify({ logs: logsToSend }),
        signal: controller.signal
      })

      window.clearTimeout(timeoutId)

      if (!response.ok) {
        throw new Error(`HTTP ${response.status}`)
      }
    } catch {
      this.buffer = [...logsToSend, ...this.buffer]
      if (this.buffer.length > MAX_BUFFER_SIZE) {
        this.buffer.splice(0, this.buffer.length - MAX_BUFFER_SIZE)
      }
    } finally {
      this.isFlushing = false
    }
  }

  destroy() {
    if (this.flushInterval !== null) {
      window.clearInterval(this.flushInterval)
    }
    void this.flush()
  }
}

export const logger = new Logger()
