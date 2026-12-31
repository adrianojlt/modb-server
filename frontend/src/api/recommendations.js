import { toTitleBody } from '../utils/titles.js'
import { apiClient } from './client.js'

// The largest page that the server accepts.
const USERS_PAGE_SIZE = 200

/** The accounts that can get a recommendation. */
export async function getRecipients() {
  const response = await apiClient.get(`/admin/users?page=0&size=${USERS_PAGE_SIZE}`)
  return response?.items ?? []
}

export function sendRecommendation(id, item, userIds, message) {
  return apiClient.post('/admin/recommendations', { id, ...toTitleBody(item), message, userIds })
}
