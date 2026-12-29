import { useCallback, useEffect, useId, useRef, useState } from 'react'
import { getSeasonEpisodes, getSeriesSeasons } from '../../api/playback.js'
import {
  SEASON_NOT_FOUND_MESSAGE,
  SERIES_NOT_FOUND_MESSAGE,
  mapPlaybackError,
} from '../../utils/playback.js'
import { formatTitleName } from '../../utils/titles.js'
import Dialog from './Dialog.jsx'
import DialogButton from './DialogButton.jsx'
import SourceSelect from './SourceSelect.jsx'

function getEpisodeLabel(episode) {
  const name = typeof episode.name === 'string' ? episode.name.trim() : ''

  return name ? `Episódio ${episode.number}: ${name}` : `Episódio ${episode.number}`
}

/** Chooses a source, a season and an episode of a series, then opens its video in a new tab. */
export default function EpisodeDialog({
  item,
  imdbId,
  playing,
  sources = [],
  sourceKey,
  onSourceChange,
  fallbackRef,
  onPlay,
  onClose,
}) {
  const id = useId()
  const mountedRef = useRef(false)
  const episodesTokenRef = useRef(0)
  const seasonsTokenRef = useRef(0)
  const [sourceLabel, setSourceLabel] = useState('')
  const [seasons, setSeasons] = useState(null)
  const [seasonNumber, setSeasonNumber] = useState(null)
  const [episodes, setEpisodes] = useState(null)
  const [episodeNumber, setEpisodeNumber] = useState(null)
  const [loading, setLoading] = useState('seasons')
  const [loadError, setLoadError] = useState('')
  const [failedLoad, setFailedLoad] = useState(null)
  const [playError, setPlayError] = useState('')
  const [submitting, setSubmitting] = useState(false)

  useEffect(() => {
    mountedRef.current = true

    return () => {
      mountedRef.current = false
      seasonsTokenRef.current += 1
      episodesTokenRef.current += 1
    }
  }, [])

  const loadEpisodes = useCallback(
    async (nextSeason) => {
      const token = ++episodesTokenRef.current
      setLoading('episodes')
      setLoadError('')
      setFailedLoad(null)
      setPlayError('')
      setEpisodes(null)
      setEpisodeNumber(null)

      try {
        const response = await getSeasonEpisodes(imdbId, nextSeason)
        if (token !== episodesTokenRef.current || !mountedRef.current) {
          return
        }

        const list = Array.isArray(response?.episodes) ? response.episodes : []
        setEpisodes(list)
        setEpisodeNumber(list.length > 0 ? list[0].number : null)
        setLoading(null)
      } catch (error) {
        if (token !== episodesTokenRef.current || !mountedRef.current) {
          return
        }

        setLoading(null)
        setFailedLoad('episodes')
        setLoadError(mapPlaybackError(error, SEASON_NOT_FOUND_MESSAGE))
      }
    },
    [imdbId],
  )

  const loadSeasons = useCallback(async () => {
    const token = ++seasonsTokenRef.current
    episodesTokenRef.current += 1
    setLoading('seasons')
    setLoadError('')
    setFailedLoad(null)
    setPlayError('')
    setSeasons(null)
    setSeasonNumber(null)
    setEpisodes(null)
    setEpisodeNumber(null)

    try {
      const response = await getSeriesSeasons(imdbId)
      if (token !== seasonsTokenRef.current || !mountedRef.current) {
        return
      }

      const list = Array.isArray(response?.seasons) ? response.seasons : []
      setSourceLabel(response?.sourceLabel ?? '')
      setSeasons(list)

      if (list.length === 0) {
        setLoading(null)
        return
      }

      const firstSeason = list[0].number
      setSeasonNumber(firstSeason)
      await loadEpisodes(firstSeason)
    } catch (error) {
      if (token !== seasonsTokenRef.current || !mountedRef.current) {
        return
      }

      setLoading(null)
      setFailedLoad('seasons')
      setLoadError(mapPlaybackError(error, SERIES_NOT_FOUND_MESSAGE))
    }
  }, [imdbId, loadEpisodes])

  useEffect(() => {
    loadSeasons()
  }, [loadSeasons])

  const seasonsReady = Array.isArray(seasons) && seasons.length > 0
  const episodesReady = Array.isArray(episodes) && episodes.length > 0
  const busy = loading !== null || submitting || playing
  const controlsDisabled = busy || !seasonsReady || !episodesReady
  const currentSourceLabel =
    sources.find((source) => source.key === sourceKey)?.label ?? sourceLabel

  const handleSourceChange = (nextSource) => {
    if (controlsDisabled) {
      return
    }

    setPlayError('')
    onSourceChange?.(nextSource)
  }

  const handleSeasonChange = (event) => {
    if (controlsDisabled) {
      return
    }

    const nextSeason = Number(event.target.value)
    setSeasonNumber(nextSeason)
    setPlayError('')
    loadEpisodes(nextSeason)
  }

  const handleEpisodeChange = (event) => {
    if (controlsDisabled) {
      return
    }

    setEpisodeNumber(Number(event.target.value))
    setPlayError('')
  }

  const handleRetry = () => {
    if (loading !== null) {
      return
    }

    if (failedLoad === 'seasons') {
      loadSeasons()
      return
    }

    if (failedLoad === 'episodes' && seasonNumber !== null) {
      loadEpisodes(seasonNumber)
    }
  }

  const handlePlay = async () => {
    if (controlsDisabled || seasonNumber === null || episodeNumber === null) {
      return
    }

    setPlayError('')
    setSubmitting(true)

    const result = await onPlay(seasonNumber, episodeNumber)

    if (!mountedRef.current) {
      return
    }

    if (result?.ok) {
      onClose()
      return
    }

    setSubmitting(false)

    if (result?.errorMessage) {
      setPlayError(result.errorMessage)
    }
  }

  return (
    <Dialog
      title="Escolher episódio"
      description={formatTitleName(item)}
      errorMessage={loadError || playError}
      fallbackRef={fallbackRef}
      onClose={onClose}
    >
      {sources.length > 0 ? (
        <div>
          <SourceSelect
            value={sourceKey}
            sources={sources}
            disabled={controlsDisabled}
            onChange={handleSourceChange}
          />
          <span className="sr-only" aria-hidden="true">{`Fonte: ${currentSourceLabel}`}</span>
        </div>
      ) : (
        currentSourceLabel && (
          <p className="text-sm text-text-muted">{`Fonte: ${currentSourceLabel}`}</p>
        )
      )}

      <div className="space-y-3">
        <div>
          <label htmlFor={`${id}-season`} className="mb-1.5 block text-sm font-medium text-text">
            Temporada
          </label>
          <select
            id={`${id}-season`}
            value={seasonNumber ?? ''}
            onChange={handleSeasonChange}
            disabled={controlsDisabled}
            className="w-full min-w-0 rounded-xl border border-border bg-canvas px-3.5 py-2.5 text-sm text-text focus:border-accent focus:outline-none focus:ring-2 focus:ring-accent/25 disabled:cursor-not-allowed disabled:opacity-60"
          >
            {(seasons ?? []).map((season) => (
              <option key={season.number} value={season.number}>
                {`Temporada ${season.number}`}
              </option>
            ))}
          </select>
        </div>

        <div>
          <label htmlFor={`${id}-episode`} className="mb-1.5 block text-sm font-medium text-text">
            Episódio
          </label>
          <select
            id={`${id}-episode`}
            value={episodeNumber ?? ''}
            onChange={handleEpisodeChange}
            disabled={controlsDisabled}
            className="w-full min-w-0 rounded-xl border border-border bg-canvas px-3.5 py-2.5 text-sm text-text focus:border-accent focus:outline-none focus:ring-2 focus:ring-accent/25 disabled:cursor-not-allowed disabled:opacity-60"
          >
            {(episodes ?? []).map((episode) => (
              <option key={episode.number} value={episode.number}>
                {getEpisodeLabel(episode)}
              </option>
            ))}
          </select>
        </div>
      </div>

      <div className="flex flex-wrap justify-end gap-2">
        {loadError && <DialogButton onClick={handleRetry}>Tentar novamente</DialogButton>}
        <DialogButton onClick={onClose}>Fechar</DialogButton>
        <DialogButton
          variant="primary"
          disabled={controlsDisabled}
          aria-disabled={controlsDisabled}
          onClick={handlePlay}
        >
          Ver
        </DialogButton>
      </div>
    </Dialog>
  )
}
