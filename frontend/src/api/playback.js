import { apiClient } from './client.js'

export function getMoviePlayback(id) {
  return apiClient.get(`/playback/movie/${encodeURIComponent(id)}`)
}

export function getSeriesPlayback(id, season, episode) {
  return apiClient.get(
    `/playback/series/${encodeURIComponent(id)}/seasons/${season}/episodes/${episode}`,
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
