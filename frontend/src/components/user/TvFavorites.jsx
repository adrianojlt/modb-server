import { useEffect, useState } from 'react'
import { apiClient } from '../../api/client.js'
import channels from '../../data/tvChannels.json'
import { useFocusFallback } from '../../hooks/useFocusFallback.js'
import { resolveFavorites } from '../../utils/tvChannels.js'
import Spinner from '../Spinner.jsx'
import LoadError from './LoadError.jsx'
import TvChannelGrid from './TvChannelGrid.jsx'

/** The TV favorites of the app, which the portal only reads. `fallbackRef` gets the focus of the button that goes away. */
export default function TvFavorites({ fallbackRef }) {
  const focusProps = useFocusFallback(fallbackRef)
  const [refreshTick, setRefreshTick] = useState(0)
  const [favorites, setFavorites] = useState(null)
  const [loadFailed, setLoadFailed] = useState(false)

  useEffect(() => {
    const controller = new AbortController()
    const { signal } = controller
    setLoadFailed(false)

    apiClient
      .get('/sync', { signal })
      .then((response) => {
        if (!signal.aborted) {
          const stored = response?.sections?.tv_channels?.payload?.favorites
          setFavorites(resolveFavorites(stored, channels))
        }
      })
      .catch(() => {
        if (!signal.aborted) {
          setLoadFailed(true)
        }
      })

    return () => controller.abort()
  }, [refreshTick])

  if (loadFailed) {
    return (
      <div {...focusProps}>
        <LoadError
          message="Não foi possível carregar os favoritos."
          onRetry={() => setRefreshTick((tick) => tick + 1)}
        />
      </div>
    )
  }

  if (!favorites) {
    return (
      <div className="flex flex-col items-center justify-center gap-3 py-16">
        <Spinner className="h-7 w-7 text-accent" />
        <p className="text-sm text-text-muted">A carregar favoritos...</p>
      </div>
    )
  }

  if (favorites.length === 0) {
    return (
      <p className="rounded-2xl border border-border bg-surface px-6 py-14 text-center text-sm font-medium text-text">
        Ainda sem favoritos. Marca-os na aplicação MoDb.
      </p>
    )
  }

  return <TvChannelGrid channels={favorites} />
}
