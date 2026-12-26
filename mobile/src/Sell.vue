<script setup lang="ts">
import { onBeforeUnmount, ref } from 'vue'
import { ImagePlus, X } from 'lucide-vue-next'
import { useRoute, useRouter } from 'vue-router'
import {
  api,
  photo,
  useSession,
  states,
  condition,
  errorText,
  type Category,
  type Item,
} from './api'
const categories = ref<Category[]>([]),
  error = ref(''),
  busy = ref(false),
  processing = ref(false)
const router = useRouter()
const session = useSession()
const editId = useRoute().params.id
const original = ref<Item>()
const loading = ref(true)
const listing = ref<
  Pick<Item, 'title' | 'condition' | 'suburb' | 'state' | 'postcode' | 'description'> & {
    categoryId: number | ''
    price: number | ''
  }
>({
  title: '',
  categoryId: '',
  condition: 'GOOD',
  price: '',
  suburb: '',
  state: 'NSW',
  postcode: '',
  description: '',
})
const images = ref<{ url: string; file: Blob }[]>([])
async function load() {
  try {
    categories.value = await api<Category[]>('/categories')
    if (editId) {
      const current = await api<Item>('/items/' + editId)
      if (current.sellerId !== session.user?.id || current.status !== 'ACTIVE') {
        throw Error('Only the seller can edit an active listing.')
      }
      original.value = current
      const { title, categoryId, condition, price, suburb, state, postcode, description } = current
      listing.value = { title, categoryId, condition, price, suburb, state, postcode, description }
    }
  } catch (e) {
    error.value = errorText(e)
  } finally {
    loading.value = false
  }
}
load()
function remove(n: number) {
  URL.revokeObjectURL(images.value.splice(n, 1)[0].url)
}
onBeforeUnmount(() => images.value.forEach((i) => URL.revokeObjectURL(i.url)))
async function select(event: Event) {
  const input = event.target as HTMLInputElement
  const files = Array.from(input.files || [])
  input.value = ''
  processing.value = true
  error.value = ''
  try {
    for (const file of files) {
      if (images.value.length === 4) throw Error('Up to 4 photos per listing.')
      const img = new Image(),
        url = URL.createObjectURL(file)
      img.src = url
      try {
        await img.decode()
        const scale = Math.min(1, 1400 / Math.max(img.naturalWidth, img.naturalHeight))
        const canvas = document.createElement('canvas')
        canvas.width = Math.max(1, Math.round(img.naturalWidth * scale))
        canvas.height = Math.max(1, Math.round(img.naturalHeight * scale))
        const ctx = canvas.getContext('2d')!
        ctx.fillStyle = '#fff'
        ctx.fillRect(0, 0, canvas.width, canvas.height)
        ctx.drawImage(img, 0, 0, canvas.width, canvas.height)
        const jpeg = await new Promise<Blob | null>((resolve) =>
          canvas.toBlob(resolve, 'image/jpeg', 0.87),
        )
        if (!jpeg) throw Error()
        images.value.push({ url: URL.createObjectURL(jpeg), file: jpeg })
      } catch {
        throw Error('Cannot read this photo. Try a JPEG or PNG.')
      } finally {
        URL.revokeObjectURL(url)
      }
    }
  } catch (e) {
    error.value = errorText(e)
  } finally {
    processing.value = false
  }
}
async function publish() {
  if (busy.value || processing.value || loading.value) return
  busy.value = true
  error.value = ''
  try {
    let item: Item
    if (editId) {
      if (!original.value) return
      const path = '/items/' + original.value.id + '?revision=' + original.value.revision
      item = await api<Item>(path, 'PUT', listing.value)
    } else {
      if (!images.value.length) throw Error('Add at least one photo.')
      const data = new FormData()
      data.append('item', new Blob([JSON.stringify(listing.value)], { type: 'application/json' }))
      images.value.forEach((i) => data.append('photos', i.file, 'listing.jpg'))
      item = await api<Item>('/items', 'POST', data)
    }
    await router.replace('/item/' + item.id)
  } catch (e) {
    error.value = errorText(e)
  } finally {
    busy.value = false
  }
}
</script>
<template>
  <header>
    <h1>{{ editId ? 'Edit listing' : 'Sell an item' }}</h1>
    <RouterLink class="icon" aria-label="Cancel" replace :to="editId ? '/item/' + editId : '/'"
      ><X
    /></RouterLink>
  </header>
  <p v-if="loading">Loading…</p>
  <p v-else-if="(editId && !original) || !categories.length" role="alert">{{ error }}</p>
  <form v-else class="stack" @submit.prevent="publish">
    <div v-if="original" class="uploads">
      <img
        v-for="id in original.photos.split(',')"
        :key="id"
        :src="photo(id)"
        alt="Current listing photo"
      />
    </div>
    <template v-else>
      <label>Photos ({{ images.length }}/4)</label>
      <div class="uploads">
        <button
          v-for="(img, n) in images"
          :key="img.url"
          type="button"
          aria-label="Remove photo"
          @click="remove(n)"
        >
          <img :src="img.url" alt="Listing preview" /><X :size="18" />
        </button>
        <label v-if="images.length < 4" class="pick"
          ><ImagePlus /><input
            type="file"
            accept="image/*"
            multiple
            :disabled="processing"
            @change="select"
            aria-label="Add photos"
        /></label>
      </div>
    </template>
    <label
      >Title<input
        required
        maxlength="150"
        v-model.trim="listing.title"
        placeholder="What are you selling?"
    /></label>
    <label
      >Category<select v-model="listing.categoryId" required>
        <option value="" disabled>Select category</option>
        <option v-for="c in categories" :key="c.id" :value="c.id">{{ c.name }}</option>
      </select></label
    >
    <div class="row">
      <label
        >Price (AUD)<input
          type="number"
          min="0"
          step="0.01"
          max="9999999999.99"
          inputmode="decimal"
          required
          v-model.number="listing.price"
          placeholder="0.00"
      /></label>
      <label
        >Condition<select v-model="listing.condition">
          <option v-for="(v, k) in condition" :value="k" :key="k">{{ v }}</option>
        </select></label
      >
    </div>
    <label
      >Description<textarea
        rows="3"
        v-model.trim="listing.description"
        maxlength="3000"
        placeholder="Size, wear and pickup details"
      ></textarea>
    </label>
    <label
      >Suburb<input
        v-model.trim="listing.suburb"
        maxlength="100"
        required
        placeholder="e.g. Newtown"
    /></label>
    <div class="row">
      <label
        >State<select v-model="listing.state">
          <option v-for="state in states" :key="state">{{ state }}</option>
        </select></label
      >
      <label
        >Postcode<input
          required
          inputmode="numeric"
          maxlength="4"
          pattern="[0-9]{4}"
          v-model="listing.postcode"
          placeholder="2042"
      /></label>
    </div>
    <p v-if="error" role="alert">{{ error }}</p>
    <button class="primary" :disabled="busy || processing">
      {{
        editId
          ? busy
            ? 'Saving…'
            : 'Save changes'
          : busy
            ? 'Publishing…'
            : processing
              ? 'Preparing photos…'
              : 'Publish listing'
      }}
    </button>
  </form>
</template>
