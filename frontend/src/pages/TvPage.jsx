import { useRef } from 'react'
import { useSearchParams } from 'react-router-dom'
import ChipLink from '../components/user/ChipLink.jsx'
import ChipRow from '../components/user/ChipRow.jsx'
import TvChannelGrid from '../components/user/TvChannelGrid.jsx'
import TvFavorites from '../components/user/TvFavorites.jsx'
import channels from '../data/tvChannels.json'
import {
  FAVORITES_FILTER,
  PORTUGAL_FILTER,
  filterChannels,
  getFilters,
  searchChannels,
} from '../utils/tvChannels.js'

const FILTERS = getFilters(channels)

function parseFilter(rawFilter) {
  return FILTERS.includes(rawFilter) ? rawFilter : PORTUGAL_FILTER
}

function getFilterPath(filter) {
  return filter === PORTUGAL_FILTER ? '/tv' : `/tv?${new URLSearchParams({ filter })}`
}

export default function TvPage() {
  const headingRef = useRef(null)
  const [searchParams, setSearchParams] = useSearchParams()

  // As it was typed: without the space at the end, a second word could not be written.
  const text = searchParams.get('q') ?? ''
  const query = text.trim()
  const filter = parseFilter(searchParams.get('filter'))
  const showFavorites = !query && filter === FAVORITES_FILTER

  const handleTextChange = (event) => {
    const next = new URLSearchParams(searchParams)
    if (event.target.value) {
      next.set('q', event.target.value)
    } else {
      next.delete('q')
    }
    // Without a new step in the history, the back button does not go letter by letter.
    setSearchParams(next, { replace: true })
  }

  const items = query ? searchChannels(channels, query) : filterChannels(channels, filter)

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold tracking-tight text-text">TV</h1>
        <p className="mt-1 text-sm text-text-muted">
          Os canais da aplicação MoDb. Cada canal abre num novo separador.
        </p>
      </div>

      <div role="search">
        <label htmlFor="tv-search-text" className="mb-1.5 block text-sm font-medium text-text">
          Pesquisar canal
        </label>
        <input
          id="tv-search-text"
          type="search"
          autoComplete="off"
          value={text}
          onChange={handleTextChange}
          className="w-full min-w-0 rounded-xl border border-border bg-canvas px-3.5 py-2.5 text-sm text-text placeholder:text-text-subtle focus:border-accent focus:outline-none focus:ring-2 focus:ring-accent/25"
        />
      </div>

      {!query && (
        <ChipRow label="Filtros dos canais" activeKey={filter}>
          {FILTERS.map((option) => (
            <ChipLink key={option} to={getFilterPath(option)} active={option === filter}>
              {option}
            </ChipLink>
          ))}
        </ChipRow>
      )}

      <section aria-labelledby="tv-list-title" className="space-y-4">
        <h2
          id="tv-list-title"
          ref={headingRef}
          tabIndex={-1}
          className="text-lg font-semibold text-text focus:outline-none"
        >
          {query ? 'Resultados' : filter}
        </h2>

        {showFavorites ? (
          <TvFavorites fallbackRef={headingRef} />
        ) : (
          <>
            <p role="status" className="text-sm text-text-muted">
              {items.length === 0
                ? `Sem resultados para "${query}".`
                : items.length === 1
                  ? '1 canal'
                  : `${items.length} canais`}
            </p>
            <TvChannelGrid channels={items} />
          </>
        )}
      </section>
    </div>
  )
}
