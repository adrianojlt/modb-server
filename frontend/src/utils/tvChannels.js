/** Rules of the TV channels, the same as in the app (`TvChannel.kt` and `TvCountries.kt`). */

const WIDEIPTV_PLAYER_URL = 'https://wideiptv.top/player'
/** Redirects to the current domain of the site, which changes from time to time. */
const DLSTREAMS_STREAM_URL = 'https://thedaddy.li/stream'

export const ALL_FILTER = 'Todos'
export const FAVORITES_FILTER = 'Favoritos'
export const PORTUGAL_FILTER = 'Portugal'

/** `wideiptv` slug of each `Desporto PT` channel, by channel ID. */
const SPORTS_SLUGS = new Map([
  [49, 'SPT1'],
  [74, 'SPT2'],
  [454, 'SPT3'],
  [289, 'SPT4'],
  [290, 'SPT5'],
  [455, 'ELEVEN1'],
  [380, 'BTV1'],
  [291, 'SPT6'],
  [456, 'ELEVEN2'],
  [457, 'ELEVEN3'],
  [458, 'ELEVEN4'],
  [459, 'ELEVEN5'],
  [540, 'Canal11'],
  [718, 'PortoCanal'],
])

/** Last words used by the catalog, by country. Doubtful ones, like `SW` or `AR`, are left out. */
const WORDS_BY_COUNTRY = {
  [PORTUGAL_FILTER]: ['Portugal', 'PT'],
  Alemanha: ['Germany', 'DE'],
  Argentina: ['Argentina'],
  Austrália: ['Australia', 'AU'],
  Bangladesh: ['BD'],
  'Bósnia e Herzegovina': ['BiH'],
  Brasil: ['Brasil', 'Brazil'],
  Bulgária: ['Bulgaria'],
  Canadá: ['Canada', 'CA'],
  Catar: ['Qatar'],
  Chéquia: ['CZ'],
  Chile: ['Chile'],
  Chipre: ['Cyprus'],
  Colômbia: ['Colombia', 'Columbia'],
  Croácia: ['Croatia'],
  Dinamarca: ['Denmark'],
  'Emirados Árabes Unidos': ['UAE'],
  Eslováquia: ['SK'],
  Espanha: ['Spain', 'ES'],
  EUA: ['USA'],
  França: ['France'],
  Grécia: ['Greece'],
  Hungria: ['Hungary'],
  Índia: ['IN'],
  Israel: ['Israel', 'Israe'],
  Itália: ['Italy'],
  Malásia: ['Malaysia'],
  México: ['Mexico', 'MX'],
  Noruega: ['Norway'],
  'Nova Zelândia': ['NZ'],
  'Países Baixos': ['Netherlands', 'Netherland', 'NL'],
  Paquistão: ['PK'],
  Polónia: ['Poland', 'PL'],
  'Reino Unido': ['UK'],
  Roménia: ['Romania', 'RO'],
  Rússia: ['Russia'],
  Sérvia: ['Serbia'],
  Suécia: ['Sweden'],
  Turquia: ['Turkey', 'TR'],
  Uruguai: ['Uruguay'],
}

const COUNTRY_BY_WORD = new Map(
  Object.entries(WORDS_BY_COUNTRY).flatMap(([country, words]) =>
    words.map((word) => [word, country]),
  ),
)

/** Country of a channel in Portuguese, or null when the last word of its name is not a country. */
export function getCountry({ id, name }) {
  if (SPORTS_SLUGS.has(id)) {
    return PORTUGAL_FILTER
  }

  const lastWord = name.trim().split(' ').at(-1).replace(/^[()]+|[()]+$/g, '')
  return COUNTRY_BY_WORD.get(lastWord) ?? null
}

/** `Todos`, `Favoritos`, `Portugal`, then the other countries, those with more channels first. */
export function getFilters(channels) {
  const counts = new Map()
  for (const channel of channels) {
    const country = getCountry(channel)
    if (country && country !== PORTUGAL_FILTER) {
      counts.set(country, (counts.get(country) ?? 0) + 1)
    }
  }

  const countries = [...counts]
    .sort(([nameA, countA], [nameB, countB]) => countB - countA || (nameA < nameB ? -1 : 1))
    .map(([country]) => country)

  return [ALL_FILTER, FAVORITES_FILTER, PORTUGAL_FILTER, ...countries]
}

/** Channels of a country or of `Todos`. The favorites are not here, because they come from the server. */
export function filterChannels(channels, filter) {
  return filter === ALL_FILTER
    ? channels
    : channels.filter((channel) => getCountry(channel) === filter)
}

/** Channels with the text in the name or in the ID, whatever their country. */
export function searchChannels(channels, query) {
  const needle = query.trim().toLowerCase()

  return channels.filter(
    ({ id, name }) => name.toLowerCase().includes(needle) || String(id).includes(needle),
  )
}

/** Addresses of the players of a channel, the default one first. */
export function getSourceUrls(id) {
  const slug = SPORTS_SLUGS.get(id)
  const streamUrl = `${DLSTREAMS_STREAM_URL}/stream-${id}.php`

  return slug ? [`${WIDEIPTV_PLAYER_URL}/${slug}`, streamUrl] : [streamUrl]
}

function isChannelId(id) {
  return Number.isSafeInteger(id) && id > 0
}

/** Channel ID of an address, or null when it is not a positive number. */
export function parseChannelId(text) {
  const id = /^\d+$/.test(text) ? Number(text) : null
  return isChannelId(id) ? id : null
}

/**
 * Channels of the favorites stored by the app, in its order.
 * They can be outside the catalog, because the events of the app offer other channels.
 */
export function resolveFavorites(favorites, channels) {
  if (!Array.isArray(favorites)) {
    return []
  }

  const catalog = new Map(channels.map((channel) => [channel.id, channel]))
  const resolved = new Map()
  for (const favorite of favorites) {
    const id = favorite?.id
    const name = typeof favorite?.name === 'string' ? favorite.name.trim() : ''
    if (isChannelId(id) && name && !resolved.has(id)) {
      resolved.set(id, catalog.get(id) ?? { id, name, logo: null })
    }
  }
  return [...resolved.values()]
}
