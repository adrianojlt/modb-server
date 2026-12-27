import { apiClient } from './client.js'

let lastRequest = Promise.resolve()

/**
 * Runs one favorites request at a time. Every answer carries the whole list, so an older answer that arrives late
 * would hide a newer change.
 */
function enqueue(task) {
  const result = lastRequest.then(task)
  lastRequest = result.catch(() => {})
  return result
}

async function readItems(request) {
  const response = await request
  return response?.items ?? []
}

export function getFavorites(options) {
  return enqueue(() => readItems(apiClient.get('/favorites', options)))
}

/**
 * Adds a search result. Answers its IMDb ID and the list after the call, or a null `imdbId` when the title has none
 * and so cannot be a favorite. A title already in the list is not sent again, because that would move it to the start.
 */
export function addFavorite({ tmdbId, type, title, year, poster }) {
  return enqueue(async () => {
    const response = await apiClient.get(`/titles/${type}/${tmdbId}/imdb-id`)
    const imdbId = response?.imdbId ?? null
    if (!imdbId) {
      return { imdbId, items: [] }
    }

    const current = await readItems(apiClient.get('/favorites'))
    if (current.some((item) => item.id === imdbId)) {
      return { imdbId, items: current }
    }

    const items = await readItems(
      apiClient.put(`/favorites/${imdbId}`, { title, year, type, poster }),
    )
    return { imdbId, items }
  })
}

export function removeFavorite(id) {
  return enqueue(() => readItems(apiClient.delete(`/favorites/${encodeURIComponent(id)}`)))
}
