/**
 * Copies the TV channels of the app, and their logos, to the portal.
 * Usage: node scripts/import-tv-channels.mjs <path of the modb repo>
 */
import { existsSync, mkdirSync, readFileSync, rmSync, writeFileSync } from 'node:fs'
import path from 'node:path'

const FRONTEND_DIR = path.resolve(import.meta.dirname, '..')
const CHANNELS_FILE = path.join(FRONTEND_DIR, 'src/data/tvChannels.json')
const LOGOS_DIR = path.join(FRONTEND_DIR, 'public/tv-logos')

const VECTOR_ATTRIBUTES = new Set(['width', 'height', 'viewportWidth', 'viewportHeight'])
const PATH_ATTRIBUTES = new Set(['fillColor', 'fillType', 'pathData'])

function readSource(file) {
  if (!existsSync(file)) {
    throw new Error(`Missing file: ${file}`)
  }
  return readFileSync(file)
}

/** Logo of each channel ID, from the Kotlin lines that match `pattern`. */
function readLogoNames(file, pattern) {
  const code = readSource(file).toString('utf8')
  const logoNames = new Map(
    [...code.matchAll(pattern)].map(([, id, logoName]) => [Number(id), logoName]),
  )

  // A line written in another way would lose its logo without notice.
  const expected = code.split('R.drawable.').length - 1
  if (logoNames.size === 0 || logoNames.size !== expected) {
    throw new Error(`Read ${logoNames.size} of ${expected} logos in ${file}: its format changed`)
  }
  return logoNames
}

/** The same rules as `TvChannel.parseCatalog` of the app. */
function parseCatalog(file) {
  let items
  try {
    items = JSON.parse(readSource(file).toString('utf8'))
  } catch (error) {
    throw new Error(`Cannot read the catalog ${file}: ${error.message}`, { cause: error })
  }

  const channels = new Map()
  for (const item of items) {
    const id = item?.id
    const name = String(item?.name ?? '').trim()
    if (Number.isInteger(id) && id > 0 && name && !channels.has(id)) {
      channels.set(id, { id, name, sortKey: name.toLowerCase() })
    }
  }

  // Not localeCompare, which gives another order than the app.
  return [...channels.values()].sort((a, b) => {
    if (a.sortKey !== b.sortKey) {
      return a.sortKey < b.sortKey ? -1 : 1
    }
    return a.id - b.id
  })
}

function readAttributes(text, allowed, file) {
  const attributes = {}
  for (const [, name, value] of text.matchAll(/([\w:]+)="([^"]*)"/g)) {
    if (name.startsWith('xmlns:')) {
      continue
    }
    const key = name.replace('android:', '')
    if (!allowed.has(key)) {
      throw new Error(`Cannot convert ${file}: unknown attribute ${name}`)
    }
    attributes[key] = value
  }
  return attributes
}

/** Converts an Android vector that only has filled paths. */
function vectorToSvg(xml, file) {
  const tags = [...xml.matchAll(/<(\w+)([^>]*)>/g)]
  const [root, ...children] = tags
  if (root?.[1] !== 'vector' || children.length === 0 || children.some(([, tag]) => tag !== 'path')) {
    throw new Error(`Cannot convert ${file}: it is not a vector with only paths`)
  }

  const { viewportWidth, viewportHeight } = readAttributes(root[2], VECTOR_ATTRIBUTES, file)
  if (!viewportWidth || !viewportHeight) {
    throw new Error(`Cannot convert ${file}: it has no viewport`)
  }

  const paths = children.map(([, , text]) => {
    const { fillColor, fillType, pathData } = readAttributes(text, PATH_ATTRIBUTES, file)
    if (!/^#[0-9A-F]{6}$/i.test(fillColor ?? '') || !pathData) {
      throw new Error(`Cannot convert ${file}: a path has no #RRGGBB color or no data`)
    }
    const fillRule = fillType === 'evenOdd' ? ' fill-rule="evenodd"' : ''
    return `  <path fill="${fillColor}"${fillRule} d="${pathData}"/>\n`
  })

  return `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${viewportWidth} ${viewportHeight}">\n${paths.join('')}</svg>\n`
}

/** File name and content of a logo in the portal. */
function readLogo(resDir, logoName) {
  for (const extension of ['webp', 'png']) {
    const file = path.join(resDir, 'drawable-nodpi', `${logoName}.${extension}`)
    if (existsSync(file)) {
      return { fileName: `${logoName}.${extension}`, content: readFileSync(file) }
    }
  }

  const vectorFile = path.join(resDir, 'drawable', `${logoName}.xml`)
  if (!existsSync(vectorFile)) {
    throw new Error(`Missing logo: ${logoName}`)
  }
  return {
    fileName: `${logoName}.svg`,
    content: vectorToSvg(readFileSync(vectorFile, 'utf8'), vectorFile),
  }
}

function importChannels(modbDir) {
  const mainDir = path.join(modbDir, 'app/src/main')
  const codeDir = path.join(mainDir, 'java/com/example/vidsrc')

  const catalog = parseCatalog(path.join(mainDir, 'assets/tv_channels.json'))
  // The curated channels come last, because their logo wins.
  const logoNames = new Map([
    ...readLogoNames(path.join(codeDir, 'TvChannelLogos.kt'), /(\d+) to R\.drawable\.(\w+)/g),
    ...readLogoNames(
      path.join(codeDir, 'TvChannel.kt'),
      /TvChannel\(id = (\d+),[^)]*?logoRes = R\.drawable\.(\w+)/g,
    ),
  ])

  const logos = new Map()
  const channels = catalog.map(({ id, name }) => {
    const logoName = logoNames.get(id)
    if (!logoName) {
      return { id, name, logo: null }
    }
    if (!logos.has(logoName)) {
      logos.set(logoName, readLogo(path.join(mainDir, 'res'), logoName))
    }
    return { id, name, logo: logos.get(logoName).fileName }
  })

  // Everything was read by now, so a failure above leaves the portal as it was.
  rmSync(LOGOS_DIR, { recursive: true, force: true })
  mkdirSync(LOGOS_DIR, { recursive: true })
  for (const { fileName, content } of logos.values()) {
    writeFileSync(path.join(LOGOS_DIR, fileName), content)
  }

  mkdirSync(path.dirname(CHANNELS_FILE), { recursive: true })
  const lines = channels.map((channel) => `  ${JSON.stringify(channel)}`)
  writeFileSync(CHANNELS_FILE, `[\n${lines.join(',\n')}\n]\n`)

  const withLogo = channels.filter((channel) => channel.logo).length
  console.log(
    `${channels.length} channels, ${withLogo} with a logo, ${channels.length - withLogo} without, ${logos.size} logo files.`,
  )
}

const modbDir = process.argv[2]
if (!modbDir) {
  console.error('Usage: node scripts/import-tv-channels.mjs <path of the modb repo>')
  process.exit(1)
}

try {
  importChannels(path.resolve(modbDir))
} catch (error) {
  console.error(error.message)
  process.exit(1)
}
