<script setup lang="ts">
import { ref, onUnmounted, nextTick } from 'vue'
import { useRoute } from 'vue-router'
import { ChevronLeft, Send, RefreshCw } from 'lucide-vue-next'
import { api, errorText, useSession, type Item } from './api'
interface Thread {
  id: number
  itemId: number
  buyerId: number
  partner: string
  title: string
  body: string
  status: string
}
interface Message {
  id: number
  senderId: number
  body: string
}
const s = useSession(),
  route = useRoute()
const threads = ref<Thread[]>([]),
  messages = ref<Message[]>([])
const error = ref(''),
  body = ref(''),
  title = ref(''),
  sending = ref(false),
  active = ref(true),
  loaded = ref(false)
const { item, buyer } = route.params
const path = item ? '/inbox/' + item + '/' + buyer : '/inbox'
let revision = 0
async function load() {
  const rev = ++revision
  try {
    if (item) {
      const list = await api<Message[]>(path)
      if (rev !== revision) return
      const scroll = list.length !== messages.value.length
      messages.value = list
      if (scroll) {
        await nextTick()
        window.scrollTo(0, document.documentElement.scrollHeight)
      }
    } else threads.value = await api<Thread[]>(path)
    error.value = ''
    loaded.value = true
  } catch (e) {
    error.value = errorText(e)
  }
}
if (item)
  api<Item>('/items/' + item)
    .then((i) => {
      title.value = i.title
      active.value = i.status === 'ACTIVE'
    })
    .catch(() => {
      active.value = false
    })
load()
const timer = window.setInterval(() => {
  if (s.user && !document.hidden) load()
}, 8000)
onUnmounted(() => clearInterval(timer))
async function send() {
  if (!body.value.trim() || sending.value) return
  sending.value = true
  try {
    await api(path, 'POST', { body: body.value.trim() })
    body.value = ''
    await load()
  } catch (e) {
    error.value = errorText(e)
  } finally {
    sending.value = false
  }
}
</script>
<template>
  <header>
    <RouterLink v-if="item" to="/inbox" class="icon" aria-label="Back to inbox"
      ><ChevronLeft
    /></RouterLink>
    <h2 class="truncate">{{ item ? title || 'Conversation' : 'Inbox' }}</h2>
    <button class="icon" aria-label="Refresh" @click="load"><RefreshCw :size="20" /></button>
  </header>
  <p v-if="error" role="alert">{{ error }}</p>
  <RouterLink v-if="!s.user" to="/account" class="primary">Sign in</RouterLink>
  <template v-else-if="item">
    <p v-if="!messages.length && loaded">Ask the seller about this item.</p>
    <div
      v-for="m in messages"
      :key="m.id"
      class="bubble"
      :class="{ out: m.senderId === s.user.id }"
    >
      {{ m.body }}
    </div>
    <form v-if="active" class="composer row" @submit.prevent="send">
      <input placeholder="Message" required v-model="body" maxlength="1000" /><button
        :disabled="sending || !body.trim()"
        aria-label="Send"
        class="icon"
      >
        <Send :size="20" />
      </button>
    </form>
    <p v-else>This listing is no longer active.</p>
  </template>
  <template v-else>
    <p v-if="loaded && !threads.length">Your conversations will appear here.</p>
    <RouterLink
      class="thread"
      v-for="t in threads"
      :key="t.id"
      :to="'/inbox/' + t.itemId + '/' + t.buyerId"
      ><b>{{ t.partner }}</b> · {{ t.title }}
      <p class="truncate">{{ t.body }}</p></RouterLink
    >
  </template>
</template>
