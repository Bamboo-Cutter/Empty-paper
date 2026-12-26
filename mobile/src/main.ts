import { createApp } from 'vue'
import { createPinia } from 'pinia'
import { createRouter, createWebHashHistory } from 'vue-router'
import App from './App.vue'
import Browse from './Browse.vue'
import Listing from './Listing.vue'
import Sell from './Sell.vue'
import Account from './Account.vue'
import Inbox from './Inbox.vue'
import './style.css'
import { useSession } from './api'

const router = createRouter({
  history: createWebHashHistory(),
  routes: [
    { path: '/', component: Browse },
    { path: '/saved', component: Browse },
    { path: '/item/:id', component: Listing },
    { path: '/item/:id/edit', component: Sell, meta: { auth: true } },
    { path: '/sell', component: Sell, meta: { auth: true } },
    { path: '/account', component: Account },
    {
      path: '/admin/categories',
      component: () => import('./Categories.vue'),
      meta: { auth: true, admin: true },
    },
    { path: '/inbox', component: Inbox, meta: { auth: true } },
    { path: '/inbox/:item/:buyer', component: Inbox, meta: { auth: true } },
    { path: '/:pathMatch(.*)*', redirect: '/' },
  ],
  scrollBehavior: (_to, _from, saved) => saved || { top: 0 },
})
router.beforeEach((to) => {
  const session = useSession()
  if (to.meta.auth && !session.user) return { path: '/account', query: { next: to.fullPath } }
  if (to.meta.admin && session.user?.role !== 'ADMIN') return '/account'
})
createApp(App).use(createPinia()).use(router).mount('#app')
