<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { api, errorText, useSession, type Item, type User } from './api'
import Cards from './Cards.vue'
const s = useSession(),
  route = useRoute(),
  router = useRouter()
const name = ref(''),
  email = ref(''),
  password = ref(''),
  error = ref('')
const register = ref(false),
  busy = ref(false),
  items = ref<Item[]>([])
async function mine() {
  try {
    items.value = await api<Item[]>('/me/items')
  } catch (e) {
    error.value = errorText(e)
  }
}
onMounted(() => {
  if (s.user) mine()
})
async function submit() {
  error.value = ''
  busy.value = true
  try {
    const credentials = { email: email.value.trim(), password: password.value }
    if (register.value) {
      await api('/auth/register', 'POST', { ...credentials, displayName: name.value.trim() })
      register.value = false
    }
    const data = await api<{ token: string; user: User }>('/auth/login', 'POST', credentials)
    s.token = data.token
    s.user = data.user
    password.value = ''
    const next = String(route.query.next || '')
    if (/^\/(sell|item\/\d+(\/edit)?|inbox(\/\d+\/\d+)?)$/.test(next)) await router.replace(next)
    else await mine()
  } catch (e) {
    error.value = errorText(e)
  } finally {
    busy.value = false
  }
}
function logout() {
  s.logout()
  items.value = []
  error.value = ''
}
function swapMode() {
  register.value = !register.value
  error.value = ''
}
</script>
<template>
  <template v-if="s.user">
    <header>
      <h1>Hi, {{ s.user.displayName }}</h1>
      <button class="link" @click="logout">Sign out</button>
    </header>
    <p>{{ s.user.email }}</p>
    <RouterLink v-if="s.user.role === 'ADMIN'" class="secondary" to="/admin/categories"
      >Manage categories</RouterLink
    >
    <div class="between section">
      <h2>My listings</h2>
      <RouterLink class="link" to="/sell">+ Sell an item</RouterLink>
    </div>
    <Cards :items="items" />
    <p v-if="!items.length && !error">Your listings will appear here.</p>
  </template>
  <form v-else class="stack" @submit.prevent="submit">
    <header>
      <h1>{{ register ? 'Create account' : 'Sign in' }}</h1>
      <span class="mark"></span>
    </header>
    <label v-if="register"
      >Display name<input v-model="name" required maxlength="100" autocomplete="nickname"
    /></label>
    <label
      >Email<input type="email" v-model="email" autocomplete="email" maxlength="254" required
    /></label>
    <label
      >Password<input
        type="password"
        v-model="password"
        required
        minlength="8"
        maxlength="72"
        :autocomplete="register ? 'new-password' : 'current-password'"
        placeholder="At least 8 characters"
    /></label>
    <button class="primary" :disabled="busy">
      {{ busy ? 'Please wait…' : register ? 'Create account' : 'Sign in' }}
    </button>
    <button type="button" class="link" :disabled="busy" @click="swapMode">
      {{ register ? 'Already a member? Sign in' : 'New here? Create account' }}
    </button>
  </form>
  <p v-if="error" role="alert">{{ error }}</p>
</template>
