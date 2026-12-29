const TYPE_LABELS = new Map([
  ['movie', 'Filme'],
  ['series', 'Série'],
])

/** What TMDB says a person is known for, with the texts of the app. */
const DEPARTMENT_LABELS = new Map([
  ['Acting', 'Representação'],
  ['Directing', 'Realização'],
  ['Writing', 'Argumento'],
  ['Production', 'Produção'],
])

export function getDepartmentLabel(department) {
  return DEPARTMENT_LABELS.get(department) ?? 'Pessoa'
}

/** Tells apart the titles of a page. A search result has no IMDb ID. */
export function getTitleKey(item) {
  return item.id ? `id-${item.id}` : `${item.type}-${item.tmdbId}`
}

/** The titles in the order of `ids`. A title that is not there keeps its place, as in the server. */
export function sortTitles(items, ids) {
  const isSorted = (item) => ids.includes(item.id)
  const sortedItems = items
    .filter(isSorted)
    .sort((first, second) => ids.indexOf(first.id) - ids.indexOf(second.id))
    .values()

  return items.map((item) => (isSorted(item) ? sortedItems.next().value : item))
}

/** Titles stored by the app can lack the year or have it as a number. */
function getYearText(year) {
  return typeof year === 'string' || typeof year === 'number' ? String(year).trim() : ''
}

/** Year and type of a title. */
export function formatTitleDetails({ year, type }) {
  return [getYearText(year), TYPE_LABELS.get(type)].filter(Boolean).join(' · ')
}

/** Name of a title for screen readers, with the details that tell apart titles with the same name. */
export function formatTitleName(item) {
  const details = formatTitleDetails(item)

  return details ? `${item.title} (${details})` : item.title
}

export function getSafePosterUrl(poster) {
  if (typeof poster !== 'string') {
    return null
  }

  try {
    return new URL(poster).protocol === 'https:' ? poster : null
  } catch {
    return null
  }
}

/** What the server stores of a title, besides its ID. */
export function toTitleBody({ title, year, type, poster }) {
  return { title, year: getYearText(year), type, poster: getSafePosterUrl(poster) }
}

export function mapTitlesError(error, fallback) {
  switch (error?.status) {
    case 429:
      return 'Demasiadas pesquisas. Aguarda um momento e tenta novamente.'
    case 502:
      return 'A pesquisa não está disponível agora. Tenta novamente mais tarde.'
    case 503:
      return 'A pesquisa não está configurada no servidor.'
    default:
      return fallback
  }
}
