import { createRouter, createWebHistory } from 'vue-router'

// 布局组件作为父级路由，业务页面挂在 el-main 内的 RouterView 中
const Layout = () => import('../components/index.vue')

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: [
    {
      path: '/',
      component: Layout,
      redirect: '/home',
      children: [
        {
          path: 'home',
          name: 'Home',
          component: () => import('../views/Home.vue'),
          meta: { title: '首页' },
        },
        {
          path: 'clothtype',
          name: 'ClothType',
          component: () => import('../views/ClothType.vue'),
          meta: { title: '衣服类型管理' },
        },
        {
          path: 'order',
          name: 'Order',
          component: () => import('../views/Order.vue'),
          meta: { title: '订单管理' },
        },
        {
          path: 'user',
          name: 'User',
          component: () => import('../views/User.vue'),
          meta: { title: '用户管理' },
        },
      ],
    },
    {
      path: '/index',
      redirect: '/home',
    },
    {
      path: '/:pathMatch(.*)*',
      redirect: '/home',
    },
  ],
})

export default router
