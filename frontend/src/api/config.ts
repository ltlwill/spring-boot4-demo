import { http } from '@/utils/request'

export interface SysConfig {
  id: number
  configKey: string
  configValue: string
  valueType: string
  configGroup: string
  configName: string
  configNameEn?: string | null
  description?: string | null
  descriptionEn?: string | null
  sortOrder: number
  updateBy?: number | null
  updateTime?: string | null
}

export const getConfigsApi = (group?: string): Promise<SysConfig[]> =>
  http.get('/configs', group ? { group } : undefined)

export const updateConfigApi = (key: string, configValue: string): Promise<SysConfig> =>
  http.put(`/configs/${encodeURIComponent(key)}`, { configValue })
