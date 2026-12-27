import { useEffect, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import { getFavorites, removeFavorite } from '../api/favorites.js'
import Spinner from '../components/Spinner.jsx'
import TitleCard from '../components/user/TitleCard.jsx'
import { formatTitleName } from '../utils/titles.js'

function getRemoveError(error) {
  // The app can store an ID that the server does not accept here.
  return error?.status === 400
    ? 'Este título não pode ser removido aqui. Remove-o na aplicação.'
    : 'Não foi possível remover o título. Tenta novamente.'
}

export default function FavoritesPage() {
  const headingRef = useRef(null)
  const [refreshTick, setRefreshTick] = useState(0)
  const [items, setItems] = useState(null)
  const [loadFailed, setLoadFailed] = useState(false)
  // By favorite ID: { saving: true } or { errorMessage }.
  const [removals, setRemovals] = useState({})
  const [announcement, setAnnouncement] = useState('')

  useEffect(() => {
    let cancelled = false
    const controller = new AbortController()
    setLoadFailed(false)

    getFavorites({ signal: controller.signal })
      .then((favorites) => {
        if (!cancelled) {
          setItems(favorites)
        }
      })
      .catch(() => {
        if (!cancelled) {
          setLoadFailed(true)
        }
      })

    return () => {
      cancelled = true
      controller.abort()
    }
  }, [refreshTick])

  const setRemoval = (id, removal) => {
    setRemovals((current) => ({ ...current, [id]: removal }))
  }

  const handleRemove = async (item, button) => {
    if (removals[item.id]?.saving) {
      return
    }

    setAnnouncement('')
    setRemoval(item.id, { saving: true })
    try {
      const favorites = await removeFavorite(item.id)
      if (document.activeElement === button) {
        // The button goes away with its title: keep the keyboard position on the page.
        headingRef.current?.focus({ preventScroll: true })
      }
      setItems(favorites)
      setRemoval(item.id, undefined)
      setAnnouncement(`${item.title} foi removido dos favoritos.`)
    } catch (error) {
      setRemoval(item.id, { errorMessage: getRemoveError(error) })
    }
  }

  return (
    <div className="space-y-6">
      <div>
        <h1
          ref={headingRef}
          tabIndex={-1}
          className="text-2xl font-bold tracking-tight text-text focus:outline-none"
        >
          Favoritos
        </h1>
        <p className="mt-1 text-sm text-text-muted">Os mesmos favoritos da aplicação MoDb.</p>
      </div>

      <p role="status" className="sr-only">
        {announcement}
      </p>

      {loadFailed ? (
        <div
          role="alert"
          className="flex flex-col gap-3 rounded-2xl border border-danger/30 bg-danger/10 p-4 sm:flex-row sm:items-center sm:justify-between"
        >
          <p className="text-sm text-danger">Não foi possível carregar os favoritos.</p>
          <button
            type="button"
            onClick={() => setRefreshTick((tick) => tick + 1)}
            className="shrink-0 cursor-pointer rounded-lg border border-danger/40 bg-canvas px-3 py-1.5 text-xs font-semibold text-danger transition-colors hover:bg-danger/15"
          >
            Tentar novamente
          </button>
        </div>
      ) : !items ? (
        <div className="flex flex-col items-center justify-center gap-3 py-16">
          <Spinner className="h-7 w-7 text-accent" />
          <p className="text-sm text-text-muted">A carregar favoritos...</p>
        </div>
      ) : items.length === 0 ? (
        <div className="rounded-2xl border border-border bg-surface px-6 py-14 text-center">
          <p className="text-sm font-medium text-text">Ainda não tens favoritos.</p>
          <Link
            to="/search"
            className="mt-4 inline-flex items-center justify-center rounded-xl bg-accent px-4 py-2.5 text-sm font-semibold text-on-accent transition-colors hover:bg-accent-hover active:bg-accent-active"
          >
            Pesquisar filmes e séries
          </Link>
        </div>
      ) : (
        <ul className="grid gap-3 sm:grid-cols-2">
          {items.map((item) => {
            const removal = removals[item.id]

            return (
              <TitleCard key={item.id} item={item} errorMessage={removal?.errorMessage}>
                <button
                  type="button"
                  aria-disabled={Boolean(removal?.saving)}
                  aria-label={`${removal?.saving ? 'A remover...' : 'Remover'}: ${formatTitleName(item)}`}
                  onClick={(event) => handleRemove(item, event.currentTarget)}
                  className="cursor-pointer rounded-lg border border-border bg-canvas px-3 py-1.5 text-xs font-medium text-text transition-colors hover:border-danger/40 hover:text-danger aria-disabled:cursor-not-allowed aria-disabled:opacity-60"
                >
                  {removal?.saving ? 'A remover...' : 'Remover'}
                </button>
              </TitleCard>
            )
          })}
        </ul>
      )}
    </div>
  )
}
