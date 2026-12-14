import { createApp } from 'vue'
import { createPinia } from 'pinia'
import 'vue-sonner/style.css'

import App from './App.vue'
import router from './router'
import { i18n } from './i18n'
import { setupDirectives } from './directives/permission'
import { clearLegacyCredential } from './utils/auth'
import './style.css'

clearLegacyCredential()

const app = createApp(App)

app.use(createPinia())
app.use(i18n)
app.use(router)

// 注册 v-permission 权限指令
setupDirectives(app)

app.mount('#app')
