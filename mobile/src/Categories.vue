<script setup lang="ts">
import { ref } from 'vue'
import { ChevronLeft, Plus, Pencil, X } from 'lucide-vue-next'
import { api, errorText, type Category } from './api'

interface Row extends Category {
  active: boolean
  listings: number
}
const root = '/admin/categories'
const rows = ref<Row[]>([])
const busy = ref(false)
const error = ref('')
const editor = ref<HTMLDialogElement>()
const selected = ref<Row>()
const name = ref('')
const message = ref('')

async function refresh() {
  busy.value = true
  error.value = ''
  try {
    rows.value = await api<Row[]>(root)
  } catch (e) {
    error.value = errorText(e)
  } finally {
    busy.value = false
  }
}
refresh()

function open(row?: Row) {
  selected.value = row
  name.value = row?.name || ''
  error.value = ''
  message.value = ''
  editor.value?.showModal()
}

async function submit(toggle = false) {
  if (busy.value) return
  const row = selected.value
  const path = row ? root + '/' + row.id : root
  busy.value = true
  error.value = ''
  try {
    if (toggle && row) {
      await api(path + '?active=' + !row.active, 'PATCH')
      message.value = row.name + (row.active ? ' deactivated.' : ' restored.')
    } else {
      await api(path, row ? 'PUT' : 'POST', { name: name.value.trim() })
      message.value = row ? 'Category renamed.' : 'Category added.'
    }
    editor.value?.close()
    await refresh()
  } catch (e) {
    error.value = errorText(e)
  } finally {
    busy.value = false
  }
}
</script>
<template>
  <header>
    <RouterLink class="icon" to="/account" aria-label="Back to account"><ChevronLeft /></RouterLink>
    <h1>Categories</h1>
    <button class="icon filter" @click="open()" :disabled="busy" aria-label="Add category">
      <Plus />
    </button>
  </header>
  <p role="status" v-if="message">{{ message }}</p>
  <p v-if="busy && !rows.length">Loading…</p>
  <div v-if="error && !editor?.open">
    <p role="alert">{{ error }}</p>
    <button class="secondary wide" @click="refresh">Retry</button>
  </div>
  <button
    v-for="row in rows"
    :key="row.id"
    class="between category"
    :disabled="busy"
    @click="open(row)"
  >
    <span
      ><b>{{ row.name }}</b
      ><small>{{
        !row.active ? 'Inactive' : row.listings + ' listing' + (row.listings === 1 ? '' : 's')
      }}</small></span
    >
    <Pencil :size="17" />
  </button>
  <dialog ref="editor" @cancel="busy && $event.preventDefault()" @close="error = ''">
    <form class="stack" @submit.prevent="submit()">
      <div class="between">
        <h2>{{ selected ? 'Edit category' : 'New category' }}</h2>
        <button
          class="icon"
          type="button"
          aria-label="Close"
          :disabled="busy"
          @click="editor?.close()"
        >
          <X />
        </button>
      </div>
      <label>Category name<input required maxlength="100" v-model="name" :disabled="busy" /></label>
      <p v-if="error" role="alert">{{ error }}</p>
      <button class="primary" :disabled="busy || !name.trim() || name.trim() === selected?.name">
        {{ selected ? 'Save name' : 'Create category' }}
      </button>
      <template v-if="selected">
        <small v-if="selected.listings">Categories with listings must stay active.</small>
        <button
          v-else
          type="button"
          class="secondary"
          :disabled="busy || name.trim() !== selected.name"
          @click="submit(true)"
        >
          {{ selected.active ? 'Deactivate' : 'Restore' }}
        </button>
      </template>
    </form>
  </dialog>
</template>
<style scoped>
.category {
  width: 100%;
  padding: 16px 4px;
  border-bottom: 1px solid var(--line);
  text-align: left;
}
.category span {
  min-width: 0;
}
.category svg {
  flex: none;
}
.category small {
  margin-top: 5px;
}
</style>
