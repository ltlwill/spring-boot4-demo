export interface SseEvent {
  event: string
  data: string
}

/**
 * 增量 SSE 解析器：只负责按行切分事件，不依赖浏览器 API，便于单元测试。
 * 空行派发事件，`:` 开头为注释（心跳），多行 data 以换行拼接。
 */
export class SseParser {
  private buffer = ''
  private eventName = ''
  private dataLines: string[] = []

  push(chunk: string): SseEvent[] {
    this.buffer += chunk
    const events: SseEvent[] = []
    let index = this.buffer.indexOf('\n')
    while (index >= 0) {
      let line = this.buffer.slice(0, index)
      this.buffer = this.buffer.slice(index + 1)
      if (line.endsWith('\r')) line = line.slice(0, -1)
      this.consume(line, events)
      index = this.buffer.indexOf('\n')
    }
    return events
  }

  flush(): SseEvent[] {
    const events: SseEvent[] = []
    if (this.buffer) {
      let line = this.buffer
      this.buffer = ''
      if (line.endsWith('\r')) line = line.slice(0, -1)
      this.consume(line, events)
    }
    this.dispatch(events)
    return events
  }

  private consume(line: string, events: SseEvent[]): void {
    if (line === '') {
      this.dispatch(events)
      return
    }
    if (line.startsWith(':')) return
    if (line.startsWith('event:')) {
      this.eventName = line.slice(6).trim()
      return
    }
    if (line.startsWith('data:')) {
      const value = line.slice(5)
      this.dataLines.push(value.startsWith(' ') ? value.slice(1) : value)
    }
  }

  private dispatch(events: SseEvent[]): void {
    if (this.dataLines.length > 0) {
      events.push({ event: this.eventName || 'message', data: this.dataLines.join('\n') })
    }
    this.eventName = ''
    this.dataLines = []
  }
}
