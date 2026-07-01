import { createRouter, createWebHistory } from 'vue-router'
import MainLayout from '@/components/MainLayoutComponent.vue'

const routes = [
  {
    // 登录路由
    path: '/login',
    name: 'login',
    component: () => import('@/views/LoginView.vue'),
  },
  {
    path: '/',
    name: 'main',
    component: MainLayout,
    children: [
      {
        // 默认路由：显示联系人列表和空聊天区域
        path: '',
        name: 'hp',
        components: {
          contactList: () => import('@/views/ContactListView.vue'),
          chat: () => import('@/views/HomepageView.vue'),
        },
      },
      {
        // 聊天路由：根据联系人 ID 显示聊天内容
        path: 'chat/:type/:uid',
        name: 'chat',
        components: {
          contactList: () => import('@/views/ContactListView.vue'),
          chat: () => import('@/views/ChatView.vue'),
        },
        props: {
          chat: true, // 将路由参数传递给 ChatView.vue
        },
      },
    ],
  },
  {
    path: '/system',
    name: 'system',
    component: () => import('@/views/system/SystemView.vue'),
  },
]

const router = createRouter({
  history: createWebHistory(),
  routes,
})

export default router
