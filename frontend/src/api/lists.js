import { toTitleBody } from '../utils/titles.js'
import { apiClient } from './client.js'
import { createQueue } from './queue.js'

const enqueue = createQueue()

async function readLists(request) {
  const response = await request
  return { watchList: response?.watchList ?? [], lists: response?.lists ?? [] }
}

/** The name goes in the query: the server refuses some of its characters in a path. */
function getListPath(name) {
  return `/lists?name=${encodeURIComponent(name)}`
}

/** A null `name` is the Watch List. */
function getItemPath(name, id) {
  return name === null
    ? `/lists/watch-list/${encodeURIComponent(id)}`
    : `/lists/items/${encodeURIComponent(id)}?name=${encodeURIComponent(name)}`
}

export function getLists(options) {
  return enqueue(() => readLists(apiClient.get('/lists', options)))
}

export function createList(name) {
  return enqueue(() => readLists(apiClient.post('/lists', { name })))
}

export function renameList(name, newName) {
  return enqueue(() => readLists(apiClient.put(getListPath(name), { name: newName })))
}

export function deleteList(name) {
  return enqueue(() => readLists(apiClient.delete(getListPath(name))))
}

export function addToList(name, id, item) {
  return enqueue(() => readLists(apiClient.put(getItemPath(name, id), toTitleBody(item))))
}

export function removeFromList(name, id) {
  return enqueue(() => readLists(apiClient.delete(getItemPath(name, id))))
}

export function orderList(name, ids) {
  // In the path, "order" takes the place of the ID of a title.
  return enqueue(() => readLists(apiClient.put(getItemPath(name, 'order'), { ids })))
}
