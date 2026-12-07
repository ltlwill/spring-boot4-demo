import { createApp } from 'vue'
import { createPinia } from 'pinia'
import 'vue-sonner/style.css'

import App from './App.vue'
import router from './router'
import { setupDirectives } from './directives/permission'
import './style.css'

const app = createApp(App)

app.use(createPinia())
app.use(router)

// 注册 v-permission 权限指令
setupDirectives(app)

app.mount('#app')
