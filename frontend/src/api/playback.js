import { apiClient } from './client.js'

function withSource(path, source) {
  return source ? `${path}?source=${encodeURIComponent(source)}` : path
}

export function getPlaybackSources(options) {
  return apiClient.get('/playback/sources', options)
}

export function getMoviePlayback(id, source) {
  return apiClient.get(withSource(`/playback/movie/${encodeURIComponent(id)}`, source))
}

export function getSeriesPlayback(id, season, episode, source) {
  return apiClient.get(
    withSource(
      `/playback/series/${encodeURIComponent(id)}/seasons/${season}/episodes/${episode}`,
      source,
    ),
  )
}

export function getSeriesSeasons(id) {
  return apiClient.get(`/playback/series/${encodeURIComponent(id)}/seasons`)
}

export function getSeasonEpisodes(id, season) {
  return apiClient.get(
    `/playback/series/${encodeURIComponent(id)}/seasons/${season}/episodes`,
  )
}
