import { useEffect, useRef, useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { apiClient } from '../api/client.js'
import Spinner from '../components/Spinner.jsx'
import LibraryActions from '../components/user/LibraryActions.jsx'
import LoadError from '../components/user/LoadError.jsx'
import SourceSelect from '../components/user/SourceSelect.jsx'
import TitleGrid from '../components/user/TitleGrid.jsx'
import TmdbNotice from '../components/user/TmdbNotice.jsx'
import { useFocusFallback } from '../hooks/useFocusFallback.js'
import { useLibrary } from '../hooks/useLibrary.js'
import { usePlaybackSources } from '../hooks/usePlaybackSources.js'
import { mapTitlesError } from '../utils/titles.js'

const MAX_QUERY_LENGTH = 100
const MAX_PAGE = 500

const TYPE_OPTIONS = [
  { value: 'all', label: 'Tudo' },
  { value: 'movie', label: 'Filmes' },
  { value: 'series', label: 'Séries' },
  { value: 'person', label: 'Pessoas' },
]

function parseType(rawType) {
  return TYPE_OPTIONS.some((option) => option.value === rawType) ? rawType : 'all'
}

function parsePage(rawPage) {
  const parsed = Number.parseInt(rawPage ?? '', 10)
  return Number.isFinite(parsed) ? Math.min(Math.max(parsed, 1), MAX_PAGE) : 1
}

function getQueryError(query) {
  if (!query) {
    return 'Escreve o filme, a série ou a pessoa que queres pesquisar.'
  }
  return query.length > MAX_QUERY_LENGTH
    ? `O texto da pesquisa pode ter no máximo ${MAX_QUERY_LENGTH} caracteres.`
    : ''
}

function getResultsMessage(items, page, totalPages, query) {
  if (items.length > 0) {
    const count = items.length === 1 ? '1 resultado' : `${items.length} resultados`
    return `${count} na página ${page} de ${totalPages}.`
  }
  if (page < totalPages) {
    return 'Esta página não tem resultados, mas há mais páginas.'
  }
  return page > 1 ? 'Esta página não tem resultados.' : `Sem resultados para "${query}".`
}

export default function SearchPage() {
  const resultsRef = useRef(null)
  const library = useLibrary()
  const playback = usePlaybackSources()
  const focusProps = useFocusFallback(resultsRef)
  const [searchParams, setSearchParams] = useSearchParams()
  const query = (searchParams.get('q') ?? '').trim()
  const type = parseType(searchParams.get('type'))
  const page = parsePage(searchParams.get('page'))
  const canSearch = !getQueryError(query)

  const [text, setText] = useState(query)
  const [formError, setFormError] = useState('')
  const [refreshTick, setRefreshTick] = useState(0)
  const [data, setData] = useState(null)
  const [loading, setLoading] = useState(canSearch)
  const [errorMessage, setErrorMessage] = useState('')

  useEffect(() => {
    setText(query)
    setFormError(query ? getQueryError(query) : '')
  }, [query])

  useEffect(() => {
    setData(null)
    setErrorMessage('')
    setLoading(canSearch)

    if (!canSearch) {
      return
    }

    let cancelled = false
    const controller = new AbortController()

    apiClient
      .get(`/titles/search?q=${encodeURIComponent(query)}&type=${type}&page=${page}`, {
        signal: controller.signal,
      })
      .then((response) => {
        if (!cancelled) {
          setData(response)
        }
      })
      .catch((error) => {
        if (!cancelled) {
          setErrorMessage(mapTitlesError(error, 'Não foi possível pesquisar. Tenta novamente.'))
        }
      })
      .finally(() => {
        if (!cancelled) {
          setLoading(false)
        }
      })

    return () => {
      cancelled = true
      controller.abort()
    }
  }, [canSearch, query, type, page, refreshTick])

  const openSearch = (nextQuery, nextType, nextPage) => {
    const next = new URLSearchParams()
    if (nextQuery) {
      next.set('q', nextQuery)
    }
    if (nextType !== 'all') {
      next.set('type', nextType)
    }
    if (nextPage > 1) {
      next.set('page', String(nextPage))
    }
    setSearchParams(next)
  }

  const handleSubmit = (event) => {
    event.preventDefault()

    const nextQuery = text.trim()
    const nextError = getQueryError(nextQuery)
    setFormError(nextError)
    if (nextError) {
      return
    }

    if (nextQuery === query && page === 1) {
      setRefreshTick((tick) => tick + 1)
    } else {
      openSearch(nextQuery, type, 1)
    }
  }

  const goToPage = (nextPage) => {
    // The page buttons go away while the next page loads: keep the keyboard position on the results.
    resultsRef.current?.focus()
    openSearch(query, type, nextPage)
  }

  const items = data?.items ?? []
  const totalPages = Math.min(data?.totalPages ?? 0, MAX_PAGE)

  return (
    <div className="space-y-6" {...focusProps}>
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div className="min-w-0">
          <h1 className="text-2xl font-bold tracking-tight text-text">Pesquisar</h1>
          <p className="mt-1 text-sm text-text-muted">
            Procura filmes, séries e pessoas, e adiciona os títulos aos favoritos e às listas da
            aplicação MoDb.
          </p>
        </div>
        <div className="w-40 shrink-0">
          <SourceSelect
            value={playback.playbackSource}
            sources={playback.playbackSources}
            onChange={playback.onPlaybackSourceChange}
          />
        </div>
      </div>

      <div className="space-y-3">
        <form onSubmit={handleSubmit} noValidate role="search">
          <label htmlFor="search-text" className="mb-1.5 block text-sm font-medium text-text">
            Filme, série ou pessoa
          </label>
          <div className="flex flex-col gap-2 sm:flex-row">
            <input
              id="search-text"
              type="search"
              autoComplete="off"
              value={text}
              onChange={(e) => setText(e.target.value)}
              aria-invalid={Boolean(formError)}
              aria-describedby={formError ? 'search-text-error' : undefined}
              className="w-full min-w-0 rounded-xl border border-border bg-canvas px-3.5 py-2.5 text-sm text-text placeholder:text-text-subtle focus:border-accent focus:outline-none focus:ring-2 focus:ring-accent/25"
            />
            <button
              type="submit"
              className="shrink-0 cursor-pointer rounded-xl bg-accent px-5 py-2.5 text-sm font-semibold text-on-accent transition-colors hover:bg-accent-hover active:bg-accent-active"
            >
              Pesquisar
            </button>
          </div>
          {formError && (
            <p
              id="search-text-error"
              role="alert"
              className="mt-2 rounded-xl border border-danger/30 bg-danger/10 px-3.5 py-2.5 text-sm text-danger"
            >
              {formError}
            </p>
          )}
        </form>

        <div
          className="inline-flex rounded-xl border border-border bg-surface p-1"
          role="group"
          aria-label="Filtrar por tipo"
        >
          {TYPE_OPTIONS.map((option) => {
            const active = option.value === type
            return (
              <button
                key={option.value}
                type="button"
                aria-pressed={active}
                onClick={() => {
                  if (!active) {
                    openSearch(query, option.value, 1)
                  }
                }}
                className={`cursor-pointer rounded-lg px-3 py-1.5 text-xs font-semibold transition-colors ${
                  active ? 'bg-accent text-on-accent' : 'text-text-muted hover:text-text'
                }`}
              >
                {option.label}
              </button>
            )
          })}
        </div>
      </div>

      <section
        ref={resultsRef}
        tabIndex={-1}
        aria-label="Resultados da pesquisa"
        className="space-y-4 focus:outline-none"
      >
        <p role="status" className="text-sm text-text-muted">
          {loading && 'A pesquisar...'}
          {!loading && data && getResultsMessage(items, page, totalPages, query)}
        </p>

        {loading && (
          <div className="flex justify-center py-12">
            <Spinner className="h-7 w-7 text-accent" />
          </div>
        )}

        {errorMessage && (
          <LoadError
            message={errorMessage}
            onRetry={() => setRefreshTick((tick) => tick + 1)}
          />
        )}

        {items.length > 0 && (
          <TitleGrid items={items} library={library} onPlay={(item) => library.playItem(item)} />
        )}

        {data && (totalPages > 1 || page > 1) && (
          <nav
            aria-label="Páginas de resultados"
            className="flex items-center justify-center gap-2 text-xs text-text-muted"
          >
            <button
              type="button"
              disabled={page <= 1}
              onClick={() => goToPage(Math.max(1, Math.min(page - 1, totalPages)))}
              className="cursor-pointer rounded-lg border border-border bg-surface px-3 py-1.5 font-medium text-text transition-colors hover:border-border-strong disabled:cursor-not-allowed disabled:opacity-40"
            >
              Anterior
            </button>
            <span className="px-2 tabular-nums">
              Página {page}
              {page <= totalPages && ` de ${totalPages}`}
            </span>
            <button
              type="button"
              disabled={page >= totalPages}
              onClick={() => goToPage(page + 1)}
              className="cursor-pointer rounded-lg border border-border bg-surface px-3 py-1.5 font-medium text-text transition-colors hover:border-border-strong disabled:cursor-not-allowed disabled:opacity-40"
            >
              Seguinte
            </button>
          </nav>
        )}
      </section>

      <TmdbNotice />

      <LibraryActions library={library} fallbackRef={resultsRef} {...playback} />
    </div>
  )
}
