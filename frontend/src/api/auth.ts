import { http } from '@/utils/request'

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
  tokenValue: string
  roles: string[]
  permissions: string[]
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
