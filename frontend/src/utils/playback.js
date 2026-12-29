export const POPUP_BLOCKED_MESSAGE =
  'O navegador bloqueou a nova janela. Permite pop-ups e tenta novamente.'
export const MOVIE_NOT_FOUND_MESSAGE = 'Título não encontrado.'
export const SERIES_NOT_FOUND_MESSAGE = 'Série não encontrada.'
export const SEASON_NOT_FOUND_MESSAGE = 'Temporada não encontrada.'
export const EPISODE_NOT_FOUND_MESSAGE = 'Episódio não encontrado.'

const UNAVAILABLE_MESSAGE =
  'O serviço de vídeos não está disponível agora. Tenta novamente mais tarde.'
const NOT_CONFIGURED_MESSAGE = 'A reprodução não está configurada no servidor.'
const DEFAULT_MESSAGE = 'Não foi possível abrir o vídeo. Tenta novamente.'

export function mapPlaybackError(error, notFoundMessage) {
  switch (error?.status) {
    case 404:
      return notFoundMessage
    case 502:
      return UNAVAILABLE_MESSAGE
    case 503:
      return NOT_CONFIGURED_MESSAGE
    default:
      return DEFAULT_MESSAGE
  }
}

/** Opens the new tab in the click, before any request. Null when the browser blocks it. */
export function openPlaybackTab() {
  const tab = window.open('about:blank', '_blank')

  if (!tab) {
    return null
  }

  tab.opener = null

  return tab
}

export function navigatePlaybackTab(tab, url) {
  if (tab.location && typeof tab.location === 'object') {
    tab.location.href = url
  } else {
    tab.location = url
  }
}
