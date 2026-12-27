import { useEffect, useRef, useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { apiClient } from '../api/client.js'
import Spinner from '../components/Spinner.jsx'
import LibraryActions from '../components/user/LibraryActions.jsx'
import LibraryTabs from '../components/user/LibraryTabs.jsx'
import TitleGrid from '../components/user/TitleGrid.jsx'
import { useFocusFallback } from '../hooks/useFocusFallback.js'
import { useLibrary } from '../hooks/useLibrary.js'

const FAVORITES_PATH = '/library'

/** A list goes in its own parameter, so that no name is taken for a fixed tab. */
function getListPath(name) {
  return `/library?${new URLSearchParams({ list: name })}`
}

function getTabs(favorites, lists, watched) {
  return [
    {
      id: 'favorites',
      path: FAVORITES_PATH,
      label: 'Favoritos',
      items: favorites,
      emptyText: 'Ainda sem favoritos. Toca na estrela de um filme ou série para o teres aqui.',
    },
    {
      id: 'watch-list',
      path: '/library?tab=watch-list',
      label: 'Watch List',
      items: lists.watchList,
      emptyText: 'Ainda sem nada para ver a seguir. Junta um filme ou série com o botão Listas.',
    },
    {
      id: 'watched',
      path: '/library?tab=watched',
      label: 'Vistos',
      items: watched,
      emptyText: 'Ainda sem filmes vistos. Marca um filme como visto para o teres aqui.',
    },
    ...lists.lists.map(({ name, items }) => ({
      listName: name,
      path: getListPath(name),
      label: name,
      items,
      emptyText: 'Esta lista está vazia. Junta um filme ou série com o botão Listas.',
    })),
  ]
}

/** The tab of the URL, or the favorites when it does not exist, such as a list deleted in the app. */
function findActiveTab(tabs, searchParams) {
  const listName = searchParams.get('list')
  const tabId = searchParams.get('tab')
  const active =
    listName === null
      ? tabs.find((tab) => tab.id === tabId)
      : tabs.find((tab) => tab.listName === listName)

  return active ?? tabs[0]
}

export default function LibraryPage() {
  const headingRef = useRef(null)
  const navigate = useNavigate()
  const [searchParams] = useSearchParams()
  const library = useLibrary()
  const focusProps = useFocusFallback(headingRef)

  const [refreshTick, setRefreshTick] = useState(0)
  const [watched, setWatched] = useState(null)
  const [loadFailed, setLoadFailed] = useState(false)

  const { favorites, lists, loadFavorites, loadLists } = library

  useEffect(() => {
    const controller = new AbortController()
    const { signal } = controller
    setLoadFailed(false)

    Promise.all([
      loadFavorites({ signal }),
      loadLists({ signal }),
      apiClient.get('/watched', { signal }).then((response) => setWatched(response?.items ?? [])),
    ]).catch(() => {
      if (!signal.aborted) {
        setLoadFailed(true)
      }
    })

    return () => controller.abort()
  }, [loadFavorites, loadLists, refreshTick])

  const tabs = favorites && lists && watched ? getTabs(favorites, lists, watched) : null
  const activeTab = tabs && findActiveTab(tabs, searchParams)

  return (
    <div className="space-y-6" {...focusProps}>
      <div>
        <h1
          ref={headingRef}
          tabIndex={-1}
          className="text-2xl font-bold tracking-tight text-text focus:outline-none"
        >
          Biblioteca
        </h1>
        <p className="mt-1 text-sm text-text-muted">A mesma biblioteca da aplicação MoDb.</p>
      </div>

      {loadFailed ? (
        <div
          role="alert"
          className="flex flex-col gap-3 rounded-2xl border border-danger/30 bg-danger/10 p-4 sm:flex-row sm:items-center sm:justify-between"
        >
          <p className="text-sm text-danger">Não foi possível carregar a biblioteca.</p>
          <button
            type="button"
            onClick={() => setRefreshTick((tick) => tick + 1)}
            className="shrink-0 cursor-pointer rounded-lg border border-danger/40 bg-canvas px-3 py-1.5 text-xs font-semibold text-danger transition-colors hover:bg-danger/15"
          >
            Tentar novamente
          </button>
        </div>
      ) : !tabs ? (
        <div className="flex flex-col items-center justify-center gap-3 py-16">
          <Spinner className="h-7 w-7 text-accent" />
          <p className="text-sm text-text-muted">A carregar biblioteca...</p>
        </div>
      ) : (
        <>
          <LibraryTabs
            tabs={tabs}
            activeTab={activeTab}
            onCreateList={() => {
              library.clearError()
              library.setNameRequest({})
            }}
          />

          <p role="status" className="sr-only">
            {`${activeTab.label}: ${activeTab.items.length === 1 ? '1 título' : `${activeTab.items.length} títulos`}.`}
          </p>

          {activeTab.listName !== undefined && (
            <div className="flex flex-wrap gap-2">
              <button
                type="button"
                aria-haspopup="dialog"
                aria-label={`Mudar nome: ${activeTab.label}`}
                onClick={() => {
                  library.clearError()
                  library.setNameRequest({ name: activeTab.listName })
                }}
                className="cursor-pointer rounded-lg border border-border bg-canvas px-3 py-2 text-xs font-medium text-text transition-colors hover:border-border-strong"
              >
                Mudar nome
              </button>
              <button
                type="button"
                aria-haspopup="dialog"
                aria-label={`Apagar lista: ${activeTab.label}`}
                onClick={() => {
                  library.clearError()
                  library.setDeletingName(activeTab.listName)
                }}
                className="cursor-pointer rounded-lg border border-border bg-canvas px-3 py-2 text-xs font-medium text-text transition-colors hover:border-danger/40 hover:text-danger"
              >
                Apagar lista
              </button>
            </div>
          )}

          {activeTab.items.length === 0 ? (
            <div className="rounded-2xl border border-border bg-surface px-6 py-14 text-center">
              <p className="text-sm font-medium text-text">{activeTab.emptyText}</p>
              <Link
                to="/search"
                className="mt-4 inline-flex items-center justify-center rounded-xl bg-accent px-4 py-2.5 text-sm font-semibold text-on-accent transition-colors hover:bg-accent-hover active:bg-accent-active"
              >
                Pesquisar
              </Link>
            </div>
          ) : (
            <TitleGrid items={activeTab.items} library={library} />
          )}
        </>
      )}

      <LibraryActions
        library={library}
        fallbackRef={headingRef}
        onListSaved={(name) => {
          // The old name of a list leaves the history with it.
          navigate(getListPath(name), { replace: library.nameRequest?.name !== undefined })
        }}
        onListDeleted={() => navigate(FAVORITES_PATH, { replace: true })}
      />
    </div>
  )
}
