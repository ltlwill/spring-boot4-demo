import { http } from '@/utils/request'
import type { SysMenu } from './menu'

export interface LoginParams {
  username: string
  password: string
}

export interface LoginResult {
  tokenName: string
  tokenValue: string
  loginId: string | number
}

export interface UserInfo {
  loginId: string | number
  username?: string | null
  nickname?: string | null
  gender?: number | null
  phone?: string | null
  email?: string | null
  tokenValue: string
  roles: string[]
  permissions: string[]
  menus: SysMenu[]
}

export interface WeComStatus {
  enabled: boolean
}

export interface WeComQrConfig {
  appid: string
  agentid: string
  redirectUri: string
  state: string
}

export function loginApi(data: LoginParams): Promise<LoginResult> {
  return http.post<LoginResult>('/auth/login', data)
}

export function logoutApi(): Promise<void> {
  return http.post<void>('/auth/logout')
}

export function getUserInfoApi(): Promise<UserInfo> {
  return http.post<UserInfo>('/auth/info')
}

export function getWeComStatusApi(): Promise<WeComStatus> {
  return http.get<WeComStatus>('/auth/wecom/status')
}

export function exchangeWeComTicketApi(ticket: string): Promise<LoginResult> {
  return http.get<LoginResult>('/auth/wecom/exchange', { ticket })
}

export function getWeComQrConfigApi(): Promise<WeComQrConfig> {
  return http.get<WeComQrConfig>('/auth/wecom/qr-config')
}
