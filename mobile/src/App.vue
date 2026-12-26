<script setup lang="ts">
import { Compass, Heart, Plus, MessageCircle, UserRound } from 'lucide-vue-next'
import { useRoute } from 'vue-router'
const route = useRoute()
</script>
<template>
  <main><RouterView :key="route.path" /></main>
  <nav v-if="!route.params.buyer" aria-label="Main navigation">
    <RouterLink to="/"><Compass />Explore</RouterLink>
    <RouterLink to="/saved"><Heart />Saved</RouterLink>
    <RouterLink to="/sell"
      ><span class="plus"><Plus /></span>Sell</RouterLink
    >
    <RouterLink to="/inbox"><MessageCircle />Inbox</RouterLink>
    <RouterLink to="/account"><UserRound />You</RouterLink>
  </nav>
</template>
