import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react'
import { getLists } from '../api/lists.js'

const ListsContext = createContext(null)

/** The lists of the user, always as the server last answered. The menu and the pages show the same ones. */
export function ListsProvider({ children }) {
  const [lists, setLists] = useState(null)
  const [loadFailed, setLoadFailed] = useState(false)

  const loadLists = useCallback(
    (options) => getLists(options).then((answer) => setLists(answer)),
    [],
  )

  useEffect(() => {
    const controller = new AbortController()
    const { signal } = controller

    loadLists({ signal }).catch(() => {
      if (!signal.aborted) {
        setLoadFailed(true)
      }
    })

    return () => controller.abort()
  }, [loadLists])

  // A page can load the lists after this first load failed.
  const listsFailed = loadFailed && !lists

  const value = useMemo(
    () => ({ lists, listsFailed, loadLists, setLists }),
    [lists, listsFailed, loadLists],
  )

  return <ListsContext.Provider value={value}>{children}</ListsContext.Provider>
}

export function useLists() {
  const context = useContext(ListsContext)
  if (!context) {
    throw new Error('useLists must be used within a ListsProvider')
  }
  return context
}
