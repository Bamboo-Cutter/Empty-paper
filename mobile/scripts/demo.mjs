// Optional local-only fixture. Run once against a fresh development database.
import { randomUUID } from 'node:crypto'
import { readFile } from 'node:fs/promises'
const base = 'http://127.0.0.1:8080/api'
const credentials = { email: randomUUID() + '@example.test', password: randomUUID() }
async function post(path, body, token) {
  const headers = {}
  if (token) headers.Authorization = 'Bearer ' + token
  if (!(body instanceof FormData)) {
    headers['Content-Type'] = 'application/json'
    body = JSON.stringify(body)
  }
  const r = await fetch(base + path, { method: 'POST', headers, body })
  if (!r.ok) throw Error(path + ' ' + r.status + ' ' + (await r.text()))
  return r.json()
}
const photos = [
  ['1543002588-bfa74002ed7e', 'Design book bundle', 18, 4, 'Ultimo', '2007'],
  ['1542291026-7eec264c27ff', 'Nike running shoes', 60, 3, 'Redfern', '2016'],
  ['1523275335684-37898b6baf30', 'Minimal white watch', 35, 3, 'Chippendale', '2008'],
  ['1516035069371-29a1b244cc32', 'Canon DSLR camera kit', 390, 1, 'Camperdown', '2050'],
  ['1485965120184-e220f721d03e', 'Single speed bicycle', 215, 5, 'Surry Hills', '2010'],
  ['1505740420928-5e560c06d30e', 'Wireless headphones', 85, 1, 'Newtown', '2042'],
  ['1567538096630-e0c55bd6374c', 'Cream accent chair', 120, 2, 'Glebe', '2037'],
]
if ((await (await fetch(base + '/items')).json()).length)
  throw Error('Please use an empty local development database.')
await post('/auth/register', { ...credentials, displayName: 'Sample seller' })
const { token } = await post('/auth/login', credentials)
for (const [key, title, price, categoryId, suburb, postcode] of photos) {
  const form = new FormData()
  const item = {
    title,
    price,
    categoryId,
    suburb,
    postcode,
    state: 'NSW',
    condition: 'GOOD',
    description: 'Demo listing for local testing. Photo via Unsplash. Not for sale.',
  }
  form.append('item', new Blob([JSON.stringify(item)], { type: 'application/json' }))
  const url = 'https://images.unsplash.com/photo-' + key + '?w=640&q=80&fit=crop&h=640'
  const bytes = process.env.DEMO_PHOTOS
    ? await readFile(process.env.DEMO_PHOTOS + '/' + key + '.jpg')
    : await (await fetch(url)).arrayBuffer()
  form.append('photos', new Blob([bytes], { type: 'image/jpeg' }), 'demo.jpg')
  await post('/items', form, token)
  console.log('Created', title)
}
