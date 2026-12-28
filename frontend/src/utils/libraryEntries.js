export const FAVORITES_PATH = '/library'

/** A list goes in its own parameter, so that no name is taken for a fixed entry. */
export function getListPath(name) {
  return `/library?${new URLSearchParams({ list: name })}`
}

/** The entries of the library, in the order of the menu: the fixed ones, and then `userLists` as the server sent them. */
export function getLibraryEntries(userLists) {
  return [
    { id: 'favorites', path: FAVORITES_PATH, label: 'Favoritos' },
    { id: 'watch-list', path: '/library?tab=watch-list', label: 'Watch List' },
    { id: 'watched', path: '/library?tab=watched', label: 'Vistos' },
    ...userLists.map(({ name, items }) => ({
      listName: name,
      path: getListPath(name),
      label: name,
      items,
    })),
  ]
}

/** The entry of the URL, or the favorites when it does not exist, such as a list deleted in the app. */
export function findActiveEntry(entries, searchParams) {
  const listName = searchParams.get('list')
  const entryId = searchParams.get('tab')
  const active =
    listName === null
      ? entries.find((entry) => entry.id === entryId)
      : entries.find((entry) => entry.listName === listName)

  return active ?? entries[0]
}
