import { createRouter, createWebHistory } from 'vue-router'

const routes = [
  {
    path: '/',
    name: 'TravelAssistant',
    component: () => import('../views/SuperAgent.vue'),
    meta: {
      title: '旅迹 AI - 智能旅行规划助手',
      description: '旅迹 AI 通过自然对话了解你的旅行偏好，为你生成个性化旅行计划'
    }
  },
  {
    path: '/love-master',
    name: 'LoveMaster',
    component: () => import('../views/LoveMaster.vue'),
    meta: {
      title: 'AI恋爱大师 - 旅迹 AI',
      description: 'AI恋爱大师提供情感问题解答与对话建议'
    }
  },
  {
    path: '/super-agent',
    redirect: '/'
  }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

// 全局导航守卫，设置文档标题
router.beforeEach((to, from, next) => {
  // 设置页面标题
  if (to.meta.title) {
    document.title = to.meta.title
  }
  next()
})

export default router
