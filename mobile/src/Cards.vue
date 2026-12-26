<script setup lang="ts">
import { Heart, MapPin } from 'lucide-vue-next'
import { type Item, money, photo, useSession } from './api'
defineProps<{ items: Item[] }>()
const s = useSession()
</script>
<template>
  <div class="grid">
    <article v-for="item in items" :key="item.id">
      <RouterLink :to="'/item/' + item.id">
        <div class="picture">
          <img :src="photo(item.photos.split(',')[0])" :alt="item.title" loading="lazy" /><b
            v-if="item.status === 'SOLD'"
            >Sold</b
          >
        </div>
        <strong>{{ money(item.price) }}</strong>
        <div class="truncate">{{ item.title }}</div>
        <small><MapPin :size="13" />{{ item.suburb }}, {{ item.state }}</small>
      </RouterLink>
      <button
        class="save icon"
        :class="{ liked: s.saved.includes(item.id) }"
        @click="s.toggle(item.id)"
        :aria-label="s.saved.includes(item.id) ? 'Unsave ' + item.title : 'Save ' + item.title"
      >
        <Heart :size="18" />
      </button>
    </article>
  </div>
</template>
