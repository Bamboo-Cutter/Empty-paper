import { defineStore } from 'pinia'
import { ref } from 'vue'
import { Capacitor } from '@capacitor/core'

export interface User {
  id: number
  email: string
  displayName: string
  role: 'USER' | 'ADMIN'
}
export interface Category {
  id: number
  name: string
  slug: string
}
export interface Item {
  revision: number
  id: number
  title: string
  categoryId: number
  category: string
  description: string
  seller: string
  sellerId: number
  price: number
  condition: string
  suburb: string
  state: string
  postcode: string
  status: 'ACTIVE' | 'SOLD' | 'REMOVED'
  createdAt: string
  photos: string
}
export const states = ['ACT', 'NSW', 'NT', 'QLD', 'SA', 'TAS', 'VIC', 'WA']
export const condition: Record<string, string> = {
  NEW: 'New',
  LIKE_NEW: 'Like new',
  GOOD: 'Good',
  FAIR: 'Fair',
  POOR: 'Poor',
}
const base = (import.meta.env.VITE_API_BASE || '').replace(/\/$/, '')
export const photo = (id: string) => base + '/api/photos/' + id
export const money = (n: number) =>
  n === 0
    ? 'Free'
    : new Intl.NumberFormat('en-AU', {
        style: 'currency',
        currency: 'AUD',
        minimumFractionDigits: Number.isInteger(n) ? 0 : 2,
      }).format(n)
export const errorText = (e: unknown) => (e instanceof Error ? e.message : 'Please try again.')

export const useSession = defineStore('session', () => {
  const user = ref<User | null>(null)
  const token = ref('')
  const saved = ref<number[]>(JSON.parse(localStorage.getItem('ep.saved') || '[]'))
  function toggle(id: number) {
    saved.value = saved.value.includes(id)
      ? saved.value.filter((n) => n !== id)
      : [id, ...saved.value]
    localStorage.setItem('ep.saved', JSON.stringify(saved.value))
  }
  function logout() {
    user.value = null
    token.value = ''
  }
  return { user, token, saved, toggle, logout }
})

export async function api<T>(path: string, method = 'GET', data?: unknown): Promise<T> {
  if (Capacitor.isNativePlatform() && !base.startsWith('https://'))
    throw Error('Set VITE_API_BASE to the HTTPS API host before building for iPhone.')
  const session = useSession()
  const headers = new Headers()
  if (session.token) headers.set('Authorization', 'Bearer ' + session.token)
  const body = data instanceof FormData ? data : JSON.stringify(data)
  if (typeof body === 'string') headers.set('Content-Type', 'application/json')
  const response = await fetch(base + '/api' + path, { method, headers, body }).catch(() => {
    throw Error('Could not reach Empty Paper. Check your connection and try again.')
  })
  if (response.status === 401 && session.token && path !== '/auth/login') {
    session.logout()
    throw Error('Your session expired. Please sign in again.')
  }
  const text = await response.text()
  let result
  try {
    result = text ? JSON.parse(text) : null
  } catch {
    result = null
  }
  if (!response.ok)
    throw Error(
      result?.detail ||
        (response.status === 413
          ? 'Photos are too large.'
          : 'Request failed (' + response.status + '). Please try again.'),
    )
  return result as T
}
