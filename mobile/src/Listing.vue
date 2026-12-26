<script setup lang="ts">
import { ref } from 'vue'
import { ChevronLeft, Heart, MapPin, MessageCircle, UserRound } from 'lucide-vue-next'
import { useRoute, useRouter } from 'vue-router'
import { api, useSession, errorText, condition, money, photo, type Item } from './api'
const route = useRoute(),
  router = useRouter(),
  s = useSession(),
  item = ref<Item>()
const error = ref(''),
  busy = ref(false)
api<Item>('/items/' + route.params.id)
  .then((data) => (item.value = data))
  .catch((e) => (error.value = errorText(e)))
async function change(status: Item['status']) {
  if (!item.value || busy.value) return
  if (status === 'REMOVED' && !confirm('Remove this listing? You cannot undo this.')) return
  busy.value = true
  error.value = ''
  try {
    await api('/items/' + item.value.id + '/status?status=' + status, 'PATCH')
    item.value.status = status
    if (status === 'REMOVED') await router.replace('/account')
  } catch (e) {
    error.value = errorText(e)
  } finally {
    busy.value = false
  }
}
function back() {
  if (history.state?.back) router.back()
  else router.replace('/')
}
</script>
<template>
  <header>
    <button class="icon" @click="back" aria-label="Back"><ChevronLeft /></button>
    <button
      v-if="item"
      aria-label="Toggle saved"
      class="icon"
      :class="{ liked: s.saved.includes(item.id) }"
      @click="s.toggle(item.id)"
    >
      <Heart />
    </button>
  </header>
  <p v-if="error" role="alert">{{ error }}</p>
  <template v-if="item">
    <div class="gallery">
      <img v-for="id in item.photos.split(',')" :key="id" :src="photo(id)" :alt="item.title" />
    </div>
    <div class="between section">
      <h1>{{ money(item.price) }}</h1>
      <span>{{ item.status === 'SOLD' ? 'Sold' : condition[item.condition] }}</span>
    </div>
    <h2>{{ item.title }}</h2>
    <p class="row"><MapPin :size="17" />{{ item.suburb }}, {{ item.state }} {{ item.postcode }}</p>
    <p class="body">{{ item.description }}</p>
    <p class="row"><UserRound :size="18" />{{ item.seller }}</p>
    <div class="stack" v-if="s.user?.id === item.sellerId">
      <button
        class="primary"
        :disabled="busy"
        @click="change(item.status === 'ACTIVE' ? 'SOLD' : 'ACTIVE')"
      >
        {{ item.status === 'ACTIVE' ? 'Mark as sold' : 'Relist item' }}
      </button>
      <RouterLink
        v-if="item.status === 'ACTIVE' && !busy"
        class="secondary"
        :to="'/item/' + item.id + '/edit'"
        replace
        >Edit listing</RouterLink
      >
      <button class="danger" :disabled="busy" @click="change('REMOVED')">Remove listing</button>
    </div>
    <RouterLink
      v-else-if="item.status === 'ACTIVE'"
      class="primary"
      :to="
        s.user
          ? '/inbox/' + item.id + '/' + s.user.id
          : { path: '/account', query: { next: route.path } }
      "
      ><MessageCircle :size="20" />{{
        s.user ? 'Message seller' : 'Sign in to message'
      }}</RouterLink
    >
  </template>
</template>
