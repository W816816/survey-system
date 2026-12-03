import './assets/main.css'
import ElementPlus from 'element-plus'//新增
import 'element-plus/dist/index.css'//新增
import * as ElementPlusIconsVue from '@element-plus/icons-vue'//新增
import { createApp } from 'vue'
import App from './App.vue'
import router from './router'

const app = createApp(App)

app.use(router)
app.use(ElementPlus)//新增

// 全局注册图标组件，模板中可直接使用 <Setting />、<Expand /> 等//新增
for (const [key, component] of Object.entries(ElementPlusIconsVue)) {//新增
  app.component(key, component)//新增
}//新增

app.mount('#app')
