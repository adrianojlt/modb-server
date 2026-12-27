import { useEffect, useRef, useState } from 'react'
import { Link, useLocation, useParams, useSearchParams } from 'react-router-dom'
import { apiClient } from '../api/client.js'
import Spinner from '../components/Spinner.jsx'
import ChipLink from '../components/user/ChipLink.jsx'
import LibraryActions from '../components/user/LibraryActions.jsx'
import LoadError from '../components/user/LoadError.jsx'
import PagedTitleGrid from '../components/user/PagedTitleGrid.jsx'
import Poster from '../components/user/Poster.jsx'
import TmdbNotice from '../components/user/TmdbNotice.jsx'
import { useFocusFallback } from '../hooks/useFocusFallback.js'
import { useLibrary } from '../hooks/useLibrary.js'
import { mapTitlesError } from '../utils/titles.js'

/** The roles with titles. */
function getRoles({ acting, directing }) {
  return [
    { id: 'acting', label: 'Representação', items: acting },
    { id: 'directing', label: 'Realização', items: directing },
  ].filter((role) => role.items.length > 0)
}

/** The role of the URL, or the one the person is known for, or the only one with titles. */
function findActiveRole(roles, requestedId, department) {
  const knownId = department === 'Directing' ? 'directing' : 'acting'

  return (
    roles.find((role) => role.id === requestedId) ??
    roles.find((role) => role.id === knownId) ??
    roles[0]
  )
}

function getTitlesMessage(role) {
  if (!role) {
    return 'Sem filmes ou séries para mostrar.'
  }
  return `${role.label}: ${role.items.length === 1 ? '1 título' : `${role.items.length} títulos`}.`
}

/** The server answers 400 to an address that is not of a person, such as `/person/abc`. */
function isUnknownPerson(error) {
  return error.status === 404 || error.status === 400
}

export default function PersonPage() {
  const headingRef = useRef(null)
  const { tmdbId } = useParams()
  const [searchParams] = useSearchParams()
  // Only when the page was opened from the search: { search, name }.
  const { state: origin } = useLocation()
  const library = useLibrary()
  const focusProps = useFocusFallback(headingRef)

  const [refreshTick, setRefreshTick] = useState(0)
  const [person, setPerson] = useState(null)
  const [loadError, setLoadError] = useState(null)

  const openedFromSearch = Boolean(origin)

  useEffect(() => {
    // The link that had the focus went away with the search.
    if (openedFromSearch) {
      headingRef.current.focus()
    }
  }, [openedFromSearch])

  useEffect(() => {
    const controller = new AbortController()
    const { signal } = controller
    setPerson(null)
    setLoadError(null)

    apiClient
      .get(`/people/${encodeURIComponent(tmdbId)}`, { signal })
      .then((response) => {
        if (!signal.aborted) {
          setPerson(response)
        }
      })
      .catch((error) => {
        if (!signal.aborted) {
          setLoadError(error)
        }
      })

    return () => controller.abort()
  }, [tmdbId, refreshTick])

  const name = person ? person.name || 'Pessoa sem nome' : (origin?.name ?? 'Pessoa')
  const roles = person ? getRoles(person) : []
  const activeRole = findActiveRole(roles, searchParams.get('role'), person?.department)

  return (
    <div className="space-y-6" {...focusProps}>
      <Link
        to={`/search${origin?.search ?? ''}`}
        className="inline-flex items-center gap-1 rounded-lg border border-border bg-canvas py-2 pl-2 pr-3 text-xs font-medium text-text transition-colors hover:border-border-strong"
      >
        <svg className="h-4 w-4" viewBox="0 0 24 24" fill="none" aria-hidden="true">
          <path
            d="M15 5l-7 7 7 7"
            stroke="currentColor"
            strokeWidth="2"
            strokeLinecap="round"
            strokeLinejoin="round"
          />
        </svg>
        {openedFromSearch ? 'Voltar à pesquisa' : 'Ir para a pesquisa'}
      </Link>

      <div className="flex items-center gap-4">
        {person && (
          <div className="w-24 shrink-0 sm:w-32">
            <Poster title={name} poster={person.photo} />
          </div>
        )}
        <h1
          ref={headingRef}
          tabIndex={-1}
          className="min-w-0 break-words text-2xl font-bold tracking-tight text-text focus:outline-none"
        >
          {name}
        </h1>
      </div>

      {roles.length > 1 && (
        <nav aria-label="Títulos da pessoa" className="flex flex-wrap gap-2">
          {roles.map((role) => (
            // Without a new step in the history, the back button of the browser always goes to the search.
            <ChipLink
              key={role.id}
              to={`?role=${role.id}`}
              replace
              state={origin}
              active={role === activeRole}
            >
              {role.label}
            </ChipLink>
          ))}
        </nav>
      )}

      <p role="status" className="text-sm text-text-muted">
        {!person && !loadError && 'A carregar pessoa...'}
        {person && getTitlesMessage(activeRole)}
      </p>

      {!person && !loadError && (
        <div className="flex justify-center py-12">
          <Spinner className="h-7 w-7 text-accent" />
        </div>
      )}

      {loadError &&
        (isUnknownPerson(loadError) ? (
          <LoadError message="Esta pessoa não existe no TMDB." />
        ) : (
          <LoadError
            message={mapTitlesError(
              loadError,
              'Não foi possível carregar a pessoa. Tenta novamente.',
            )}
            onRetry={() => setRefreshTick((tick) => tick + 1)}
          />
        ))}

      {activeRole && (
        <PagedTitleGrid key={activeRole.id} items={activeRole.items} library={library} />
      )}

      <TmdbNotice />

      <LibraryActions library={library} fallbackRef={headingRef} />
    </div>
  )
}
