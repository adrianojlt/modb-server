import { useEffect, useState } from 'react'
import { getPlaybackSources } from '../api/playback.js'
import {
  FALLBACK_PLAYBACK_SOURCES,
  getStoredPlaybackSource,
  saveStoredPlaybackSource,
} from '../utils/playback.js'

/**
 * The sources of the videos and the chosen one, which this browser keeps. The answer has the names of the props of
 * `LibraryActions`.
 */
export function usePlaybackSources() {
  const [playbackSources, setPlaybackSources] = useState(FALLBACK_PLAYBACK_SOURCES)
  const [configuredSource, setConfiguredSource] = useState('vidsrc')
  const [storedSource, setStoredSource] = useState(() => getStoredPlaybackSource())
  const [sourcesLoaded, setSourcesLoaded] = useState(false)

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

  const playbackSource = playbackSources.some((source) => source.key === storedSource)
    ? storedSource
    : playbackSources.some((source) => source.key === configuredSource)
      ? configuredSource
      : (playbackSources[0]?.key ?? 'vidsrc')
  const playbackOverride = storedSource
    ? storedSource
    : sourcesLoaded && playbackSource !== configuredSource
      ? playbackSource
      : null

  const onPlaybackSourceChange = (key) => {
    setStoredSource(key)
    saveStoredPlaybackSource(key)
  }

  return { playbackSources, playbackSource, playbackOverride, onPlaybackSourceChange }
}
