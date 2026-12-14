/// <reference types="vite/client" />

interface ImportMetaEnv {
  readonly VITE_APP_TITLE: string
  readonly VITE_APP_TITLE_EN?: string
  readonly VITE_API_BASE_URL: string
}

interface ImportMeta {
  readonly env: ImportMetaEnv
}

interface WwLoginOptions {
  id: string
  appid: string
  agentid: string
  redirect_uri: string
  state?: string
  href?: string
  lang?: string
}

interface Window {
  WwLogin?: new (options: WwLoginOptions) => object
}

// vue-office 官方 d.ts 未声明为 Vue 组件，这里按实际渲染组件补充类型
declare module '@vue-office/docx' {
  import type { DefineComponent } from 'vue'
  const VueOfficeDocx: DefineComponent<{
    src: string | ArrayBuffer | Blob
    requestOptions?: unknown
    options?: unknown
  }>
  export default VueOfficeDocx
}

declare module '@vue-office/excel' {
  import type { DefineComponent } from 'vue'
  const VueOfficeExcel: DefineComponent<{
    src: string | ArrayBuffer | Blob
    requestOptions?: unknown
    options?: unknown
  }>
  export default VueOfficeExcel
}

declare module '@vue-office/pptx' {
  import type { DefineComponent } from 'vue'
  const VueOfficePptx: DefineComponent<{
    src: string | ArrayBuffer | Blob
    requestOptions?: unknown
    options?: unknown
  }>
  export default VueOfficePptx
}
