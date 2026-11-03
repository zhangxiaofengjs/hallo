import { UserRoleEnum } from '@/enums/userEnum'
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
    // 后台管理仅全局管理员可进：菜单里已隐藏入口，但直接输入 URL 也必须拦住
    meta: { title: '后台管理', requiresAdmin: true },
  },
  {
    path: '/403',
    name: 'forbidden',
    component: () => import('@/views/error/ForbiddenView.vue'),
    meta: { title: '无权访问' },
  },
]

const router = createRouter({
  history: createWebHistory(),
  routes,
})

// 导航守卫：后台管理仅全局管理员可进；聊天路由阻止跳转到已不存在的会话（被删除的好友/群组等）
// sessionUids 持久化到 localStorage，刷新后立即可用不闪白；首次登录为 null 则放行
router.beforeEach((to, _from, next) => {
  const loginUserStore = useLoginUserStore()

  if (to.meta.requiresAdmin) {
    // 未登录（无 token）交给登录页处理；已登录但非管理员落到 403
    if (!loginUserStore.loginToken) {
      next({ path: '/login', replace: true })
      return
    }
    if (loginUserStore.user?.role !== UserRoleEnum.ADMIN) {
      next({ path: '/403', replace: true })
      return
    }
  }

  if (to.name === 'chat') {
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
