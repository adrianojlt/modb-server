/**
 * Runs the requests of one resource one at a time. Every answer carries the whole resource, so an older answer that
 * arrives late would hide a newer change.
 */
export function createQueue() {
  let lastRequest = Promise.resolve()

  return function enqueue(task) {
    const result = lastRequest.then(task)
    lastRequest = result.catch(() => {})
    return result
  }
}
