/** 会话列表滚动位置快照：切页签时 keep-alive 会摘挂 DOM 并丢失 scrollTop，回来时按此恢复 */
export interface ScrollSnapshot {
  top: number
  atBottom: boolean
}

export interface ScrollMetrics {
  scrollTop?: number
  scrollHeight: number
  clientHeight: number
}

const NEAR_BOTTOM_THRESHOLD = 120

export function captureScroll(metrics: ScrollMetrics, threshold = NEAR_BOTTOM_THRESHOLD): ScrollSnapshot {
  const top = metrics.scrollTop ?? 0
  return {
    top,
    atBottom: metrics.scrollHeight - top - metrics.clientHeight < threshold,
  }
}

/** 用户离开时停在底部则回来继续看最新消息，否则回到原来的阅读位置 */
export function restoredScrollTop(metrics: ScrollMetrics, snapshot: ScrollSnapshot): number {
  return snapshot.atBottom ? Math.max(0, metrics.scrollHeight - metrics.clientHeight) : snapshot.top
}
