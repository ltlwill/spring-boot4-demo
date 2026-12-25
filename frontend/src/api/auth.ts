import type { AxiosRequestConfig } from 'axios'
import { http } from '@/utils/request'
import type { SysMenu } from './menu'

export interface LoginParams {
  username: string
  password: string
  rememberMe: boolean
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
  hasPassword?: boolean
  tokenValue: string
  roles: string[]
  permissions: string[]
  menus: SysMenu[]
}

export interface ChangePasswordParams {
  oldPassword: string
  newPassword: string
}

export interface WeComStatus {
  enabled: boolean
}

export interface LoginConfig {
  autoLoginDays: number
}

export interface WeComQrConfig {
  appid: string
  agentid: string
  redirectUri: string
  state: string
}

export function loginApi(data: LoginParams, config?: AxiosRequestConfig): Promise<LoginResult> {
  return http.post<LoginResult>('/auth/login', data, config)
}

export function logoutApi(): Promise<void> {
  return http.post<void>('/auth/logout', undefined, { skipAuthRecovery: true })
}

export function getUserInfoApi(): Promise<UserInfo> {
  return http.post<UserInfo>('/auth/info', undefined, { authReplay: true })
}

export function changePasswordApi(data: ChangePasswordParams): Promise<void> {
  return http.put<void>('/auth/password', data)
}

export function getWeComStatusApi(): Promise<WeComStatus> {
  return http.get<WeComStatus>('/auth/wecom/status')
}

export function getLoginConfigApi(): Promise<LoginConfig> {
  return http.get<LoginConfig>('/auth/login-config')
}

export function exchangeWeComTicketApi(ticket: string): Promise<LoginResult> {
  return http.get<LoginResult>('/auth/wecom/exchange', { ticket })
}

export function getWeComQrConfigApi(): Promise<WeComQrConfig> {
  return http.get<WeComQrConfig>('/auth/wecom/qr-config')
}
