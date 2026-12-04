export interface ApiResult<T = unknown> {
  code: number
  message: string
  data: T
  timestamp: number
}
