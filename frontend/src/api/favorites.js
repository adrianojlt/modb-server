import { toTitleBody } from '../utils/titles.js'
import { apiClient } from './client.js'
import { createQueue } from './queue.js'

const enqueue = createQueue()

async function readItems(request) {
  const response = await request
  return response?.items ?? []
}

export function getFavorites(options) {
  return enqueue(() => readItems(apiClient.get('/favorites', options)))
}

/** A title already in the list is not sent again, because that would move it to the start. */
export function addFavorite(id, item) {
  return enqueue(async () => {
    const current = await readItems(apiClient.get('/favorites'))
    if (current.some((favorite) => favorite.id === id)) {
      return current
    }

    return readItems(apiClient.put(`/favorites/${encodeURIComponent(id)}`, toTitleBody(item)))
  })
}

export function removeFavorite(id) {
  return enqueue(() => readItems(apiClient.delete(`/favorites/${encodeURIComponent(id)}`)))
}

export function orderFavorites(ids) {
  return enqueue(() => readItems(apiClient.put('/favorites/order', { ids })))
}
