<script setup lang="ts">
import { computed, ref, watch, onUnmounted } from 'vue'
import { useRoute } from 'vue-router'
import {
  MapPin,
  ChevronDown,
  Search,
  SlidersHorizontal,
  X,
  Layers,
  Heart,
  ArrowDownUp,
} from 'lucide-vue-next'
import { api, states, type Category, type Item, useSession, errorText } from './api'
import Cards from './Cards.vue'

const saved = useRoute().path === '/saved'
const session = useSession()
const categories = ref<Category[]>([]),
  items = ref<Item[]>([])
const q = ref(''),
  state = ref(''),
  category = ref(0),
  sort = ref('newest')
const busy = ref(true),
  more = ref(false),
  error = ref(''),
  filters = ref<HTMLDialogElement>()
const title = computed(() =>
  q.value
    ? 'Search results'
    : category.value
      ? categories.value.find((c) => c.id === category.value)?.name
      : 'Fresh finds',
)
let page = 0,
  version = 0,
  timer: number
async function load(append = false) {
  const id = ++version
  busy.value = true
  error.value = ''
  try {
    if (saved) {
      const results = await Promise.all(
        session.saved.map((n) =>
          api<Item>('/items/' + n).catch((e) => {
            if (e.message === 'Listing unavailable') return null
            throw e
          }),
        ),
      )
      if (id === version) items.value = results.filter((i): i is Item => !!i)
      return
    }
    const next = append ? page + 1 : 0
    const query = new URLSearchParams({
      kw: q.value,
      state: state.value,
      category: String(category.value),
      sort: sort.value,
      page: String(next),
    })
    const [cats, list] = await Promise.all([
      categories.value.length ? categories.value : api<Category[]>('/categories'),
      api<Item[]>('/items?' + query),
    ])
    if (id !== version) return
    categories.value = cats
    items.value = append ? [...items.value, ...list] : list
    more.value = list.length === 20
    page = next
  } catch (e) {
    if (id === version) error.value = errorText(e)
  } finally {
    if (id === version) busy.value = false
  }
}
watch([q, state, sort, category, () => (saved ? session.saved : null)], () => {
  version++
  busy.value = true
  clearTimeout(timer)
  timer = window.setTimeout(() => load(), 220)
})
onUnmounted(() => clearTimeout(timer))
load()
function reset() {
  state.value = ''
  category.value = 0
  q.value = ''
  sort.value = 'newest'
}
function clearFilters() {
  q.value = ''
  state.value = ''
  category.value = 0
}
</script>
<template>
  <template v-if="!saved">
    <header>
      <h1 class="wordmark"><span class="mark"></span>Empty Paper</h1>
      <button @click="filters?.showModal()" class="location">
        <MapPin :size="16" />{{ state || 'Australia' }}<ChevronDown :size="15" />
      </button>
    </header>
    <div class="row">
      <label class="search"
        ><Search :size="20" /><input
          v-model="q"
          type="search"
          placeholder="Search second-hand finds"
          aria-label="Search"
      /></label>
      <button aria-label="Filters" class="filter icon" @click="filters?.showModal()">
        <SlidersHorizontal :size="20" />
      </button>
    </div>
    <div class="chips">
      <button :class="{ on: category === 0 }" @click="category = 0">
        <Layers :size="15" />All
      </button>
      <button
        v-for="c in categories"
        :key="c.id"
        :class="{ on: category === c.id }"
        @click="category = c.id"
      >
        {{ c.name }}
      </button>
    </div>
    <div class="between section">
      <h2>{{ title }}</h2>
      <label class="sort"
        ><ArrowDownUp :size="14" /><select v-model="sort" aria-label="Sort">
          <option value="newest">Newest</option>
          <option value="low">Price ↑</option>
          <option value="high">Price ↓</option>
        </select></label
      >
    </div>
    <dialog ref="filters" @click.self="filters?.close()">
      <form method="dialog" class="stack">
        <div class="between">
          <h2>Filters</h2>
          <button class="icon" aria-label="Close"><X /></button>
        </div>
        <label
          >Location<select v-model="state">
            <option value="">All Australia</option>
            <option v-for="s in states" :key="s">{{ s }}</option>
          </select></label
        >
        <label
          >Category<select v-model="category">
            <option :value="0">All categories</option>
            <option v-for="c in categories" :key="c.id" :value="c.id">{{ c.name }}</option>
          </select></label
        >
        <button class="primary">Show results</button
        ><button
          type="button"
          @click="reset"
        >
          Reset all
        </button>
      </form>
    </dialog>
  </template>
  <template v-else
    ><header>
      <h1>Saved</h1>
      <Heart />
    </header>
    <p>Saved on this device</p></template
  >
  <div v-if="error" class="empty">
    <p role="alert">{{ error }}</p>
    <button class="secondary" @click="load()">Retry</button
    ><RouterLink v-if="!session.user" to="/account">Sign in</RouterLink>
  </div>
  <template v-else>
    <Cards :items="items" />
    <p v-if="busy" class="empty">Loading…</p>
    <div v-else-if="!items.length" class="empty">
      <h2>
        {{
          saved ? 'No saved finds yet' : q || category || state ? 'No matches' : 'No listings yet'
        }}
      </h2>
      <RouterLink v-if="saved" class="primary" to="/">Explore listings</RouterLink>
      <button
        v-else-if="q || category || state"
        class="secondary"
        @click="clearFilters"
      >
        Clear filters
      </button>
      <RouterLink v-else class="primary" to="/sell">List the first item</RouterLink>
    </div>
    <button v-else-if="more" class="secondary wide" @click="load(true)">Load more</button>
  </template>
</template>
