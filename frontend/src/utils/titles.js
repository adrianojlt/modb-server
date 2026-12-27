const TYPE_LABELS = new Map([
  ['movie', 'Filme'],
  ['series', 'Série'],
])

/** Year and type of a title. Favorites stored by the app can lack them or have values of another kind. */
export function formatTitleDetails({ year, type }) {
  const yearLabel = typeof year === 'string' || typeof year === 'number' ? String(year).trim() : ''

  return [yearLabel, TYPE_LABELS.get(type)].filter(Boolean).join(' · ')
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
