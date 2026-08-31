import { useLoginUserStore } from '@/stores/loginUserStore'
import MainLayout from '@/views/layout/MainLayoutView.vue'
import { createRouter, createWebHistory } from 'vue-router'

const routes = [
  {
    // 登录路由
    path: '/login',
    name: 'login',
    component: () => import('@/views/login/LoginView.vue'),
  },
  {
    // 注册路由
    path: '/register',
    name: 'register',
    component: () => import('@/views/register/RegisterView.vue'),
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
          contactList: () => import('@/views/sidebar/ContactListView.vue'),
          chat: () => import('@/views/homepage/HomePageView.vue'),
        },
      },
      {
        // 聊天路由：根据联系人 ID 显示聊天内容
        path: 'chat/:type/:uid',
        name: 'chat',
        components: {
          contactList: () => import('@/views/sidebar/ContactListView.vue'),
          chat: () => import('@/views/chat/ChatView.vue'),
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
    meta: { title: '后台管理' },
  },
]

const router = createRouter({
  history: createWebHistory(),
  routes,
})

// 导航守卫：阻止跳转到已不存在的会话（被删除的好友/群组等）
// sessionUids 持久化到 localStorage，刷新后立即可用不闪白；首次登录为 null 则放行
router.beforeEach((to, _from, next) => {
  if (to.name === 'chat') {
    const loginUserStore = useLoginUserStore()
    const uid = to.params.uid as string | undefined

    if (uid && loginUserStore.sessionUids !== null && !loginUserStore.sessionUids.has(uid)) {
      // replace: true 替换当前历史条目而非追加，保持后退/前进链的连续性
      next({ path: '/', replace: true })
      return
    }
  }
  next()
})

// 根据路由 meta 统一设置浏览器标签页标题
router.afterEach((to) => {
  document.title = (to.meta.title as string) || 'Hallo!'
})

export default router
