import { useEffect, useRef, useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { apiClient } from '../api/client.js'
import { getPlaybackSources } from '../api/playback.js'
import Spinner from '../components/Spinner.jsx'
import LibraryActions from '../components/user/LibraryActions.jsx'
import LibraryTabs from '../components/user/LibraryTabs.jsx'
import LoadError from '../components/user/LoadError.jsx'
import SortableTitleGrid from '../components/user/SortableTitleGrid.jsx'
import SourceSelect from '../components/user/SourceSelect.jsx'
import TitleGrid from '../components/user/TitleGrid.jsx'
import { useFocusFallback } from '../hooks/useFocusFallback.js'
import { useLibrary } from '../hooks/useLibrary.js'
import {
  FAVORITES_PATH,
  findActiveEntry,
  getLibraryEntries,
  getListPath,
} from '../utils/libraryEntries.js'
import {
  FALLBACK_PLAYBACK_SOURCES,
  getStoredPlaybackSource,
  saveStoredPlaybackSource,
} from '../utils/playback.js'

function getTabs(favorites, lists, watched) {
  const fixedTabs = {
    favorites: {
      items: favorites,
      emptyText: 'Ainda sem favoritos. Toca na estrela de um filme ou série para o teres aqui.',
    },
    'watch-list': {
      items: lists.watchList,
      emptyText: 'Ainda sem nada para ver a seguir. Junta um filme ou série com o botão Listas.',
    },
    watched: {
      items: watched,
      emptyText: 'Ainda sem filmes vistos. Marca um filme como visto para o teres aqui.',
    },
  }

  return getLibraryEntries(lists.lists).map((entry) => ({
    emptyText: 'Esta lista está vazia. Junta um filme ou série com o botão Listas.',
    ...entry,
    ...fixedTabs[entry.id],
  }))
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
  const [playbackSources, setPlaybackSources] = useState(FALLBACK_PLAYBACK_SOURCES)
  const [configuredSource, setConfiguredSource] = useState('vidsrc')
  const [storedSource, setStoredSource] = useState(() => getStoredPlaybackSource())
  const [sourcesLoaded, setSourcesLoaded] = useState(false)

  const { favorites, lists, loadFavorites, loadLists } = library

  useEffect(() => {
    const controller = new AbortController()
    const { signal } = controller

    getPlaybackSources({ signal })
      .then((response) => {
        if (signal.aborted || !response) {
          return
        }

        if (Array.isArray(response.sources) && response.sources.length > 0) {
          setPlaybackSources(response.sources)
        }
        setConfiguredSource(response.source || 'vidsrc')
        setSourcesLoaded(true)
      })
      .catch(() => {
        if (!signal.aborted) {
          setSourcesLoaded(true)
        }
      })

    return () => controller.abort()
  }, [])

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
  const activeTab = tabs && findActiveEntry(tabs, searchParams)
  const heading = activeTab && !loadFailed ? activeTab.label : 'Biblioteca'
  const selectedSource = playbackSources.some((source) => source.key === storedSource)
    ? storedSource
    : playbackSources.some((source) => source.key === configuredSource)
      ? configuredSource
      : (playbackSources[0]?.key ?? 'vidsrc')
  const playbackOverride = storedSource
    ? storedSource
    : sourcesLoaded && selectedSource !== configuredSource
      ? selectedSource
      : null

  const changeSource = (key) => {
    setStoredSource(key)
    saveStoredPlaybackSource(key)
  }

  return (
    <div className="space-y-6" {...focusProps}>
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div className="min-w-0">
          <h1
            ref={headingRef}
            tabIndex={-1}
            className="break-words text-2xl font-bold tracking-tight text-text focus:outline-none"
          >
            {heading}
          </h1>
          <p className="mt-1 text-sm text-text-muted">A mesma biblioteca da aplicação MoDb.</p>
        </div>
        <div className="w-40 shrink-0">
          <SourceSelect
            value={selectedSource}
            sources={playbackSources}
            onChange={changeSource}
          />
        </div>
      </div>

      {loadFailed ? (
        <LoadError
          message="Não foi possível carregar a biblioteca."
          onRetry={() => setRefreshTick((tick) => tick + 1)}
        />
      ) : !tabs ? (
        <div className="flex flex-col items-center justify-center gap-3 py-16">
          <Spinner className="h-7 w-7 text-accent" />
          <p className="text-sm text-text-muted">A carregar biblioteca...</p>
        </div>
      ) : (
        <>
          {/* On desktop, the side menu has the lists. */}
          <div className="lg:hidden">
            <LibraryTabs
              tabs={tabs}
              activeTab={activeTab}
              onCreateList={() => {
                library.clearError()
                library.setNameRequest({})
              }}
            />
          </div>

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
          ) : activeTab.id === 'watched' ? (
            <TitleGrid
              items={activeTab.items}
              library={library}
              onPlay={(item) => library.playItem(item, playbackOverride)}
            />
          ) : (
            // The key ends a drag when the user goes to another list.
            <SortableTitleGrid
              key={activeTab.path}
              items={library.getShownItems(activeTab)}
              library={library}
              onOrder={(ids) => library.saveOrder(activeTab, ids)}
              onPlay={(item) => library.playItem(item, playbackOverride)}
            />
          )}
        </>
      )}

      <LibraryActions
        library={library}
        fallbackRef={headingRef}
        playbackSources={playbackSources}
        playbackSource={selectedSource}
        playbackOverride={playbackOverride}
        onPlaybackSourceChange={changeSource}
        onListSaved={(name) => {
          // The old name of a list leaves the history with it.
          navigate(getListPath(name), { replace: library.nameRequest?.name !== undefined })
        }}
        onListDeleted={() => navigate(FAVORITES_PATH, { replace: true })}
      />
    </div>
  )
}
