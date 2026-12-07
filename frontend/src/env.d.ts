/// <reference types="vite/client" />

interface ImportMetaEnv {
  readonly VITE_APP_TITLE: string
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
