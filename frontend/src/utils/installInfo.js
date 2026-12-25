import { formatDateTime, formatDeviceType, formatNumber } from './adminFormat.js'

const NETWORK_TYPE_LABELS = new Map([
  ['wifi', 'Wi-Fi'],
  ['ethernet', 'Ethernet'],
  ['mobile', 'Dados móveis'],
  ['other', 'Outra'],
  ['none', 'Sem ligação'],
])

// `info` comes from a public endpoint, so any field can have any JSON type.
// Each formatter returns null for a value it does not expect.

function formatText(value) {
  return typeof value === 'string' ? value.trim() || null : null
}

function formatBoolean(value) {
  if (typeof value !== 'boolean') {
    return null
  }
  return value ? 'Sim' : 'Não'
}

function formatWithUnit(unit) {
  return (value) => (typeof value === 'number' ? `${formatNumber(value)}${unit}` : null)
}

function formatMegabytes(value) {
  if (typeof value !== 'number') {
    return null
  }
  return value < 1024
    ? `${formatNumber(value)} MB`
    : `${formatNumber(Math.round((value / 1024) * 10) / 10)} GB`
}

function formatTimestamp(value) {
  const text = typeof value === 'number' ? formatDateTime(value) : '-'
  return text === '-' ? null : text
}

function formatNetworkType(value) {
  return NETWORK_TYPE_LABELS.get(value) ?? formatText(value)
}

function formatAnyValue(value) {
  if (value === null) {
    return null
  }
  if (Array.isArray(value)) {
    return value.map(formatAnyValue).filter(Boolean).join(', ')
  }
  if (typeof value === 'object') {
    return Object.entries(value)
      .map(([key, nested]) => [key, formatAnyValue(nested)])
      .filter(([, text]) => text)
      .map(([key, text]) => `${key}: ${text}`)
      .join('; ')
  }
  return formatBoolean(value) ?? String(value).trim()
}

/** Groups with at least one value. What no group could show ends up under "Outros". */
export function getInstallInfoGroups(install) {
  const info = install.info ?? {}
  const shownKeys = new Set()

  const infoRow = (key, label, format = formatText) => {
    const value = format(info[key])
    if (value) {
      shownKeys.add(key)
    }
    return { key, label, value }
  }

  // Shown by the page next to the editable name.
  infoRow('userName')

  const groups = [
    {
      title: 'Aparelho',
      rows: [
        {
          key: 'deviceType',
          label: 'Tipo',
          value: install.deviceType && formatDeviceType(install.deviceType),
        },
        infoRow('deviceName', 'Nome do aparelho'),
        infoRow('manufacturer', 'Fabricante'),
        infoRow('brand', 'Marca'),
        infoRow('model', 'Modelo'),
        infoRow('androidVersion', 'Versão do Android'),
        infoRow('securityPatch', 'Atualização de segurança'),
        infoRow('abi', 'Arquitetura'),
        infoRow('ramMb', 'Memória RAM', formatMegabytes),
        infoRow('storageTotalMb', 'Armazenamento total', formatMegabytes),
        infoRow('storageFreeMb', 'Armazenamento livre', formatMegabytes),
        infoRow('screenWidthPx', 'Largura do ecrã', formatWithUnit(' px')),
        infoRow('screenHeightPx', 'Altura do ecrã', formatWithUnit(' px')),
        infoRow('densityDpi', 'Densidade do ecrã', formatWithUnit(' dpi')),
        infoRow('batteryPercent', 'Bateria', formatWithUnit('%')),
        infoRow('charging', 'A carregar', formatBoolean),
        infoRow('androidId', 'Android ID'),
      ],
    },
    {
      title: 'Rede',
      rows: [
        { key: 'lastIp', label: 'IP público', value: install.lastIp },
        infoRow('localIp', 'IP local'),
        infoRow('networkType', 'Tipo de ligação', formatNetworkType),
        infoRow('vpnActive', 'VPN ativa', formatBoolean),
        infoRow('carrier', 'Operadora'),
      ],
    },
    {
      title: 'Região',
      rows: [
        infoRow('simCountry', 'País do SIM'),
        infoRow('locale', 'Idioma'),
        infoRow('timeZone', 'Fuso horário'),
      ],
    },
    {
      title: 'App',
      rows: [
        { key: 'appVersion', label: 'Versão da app', value: install.appVersion },
        infoRow('firstInstallTimeMs', 'Instalada em', formatTimestamp),
        infoRow('lastUpdateTimeMs', 'Atualizada em', formatTimestamp),
        infoRow('webViewVersion', 'Versão do WebView'),
      ],
    },
  ]

  const otherRows = Object.entries(info)
    .filter(([key]) => !shownKeys.has(key))
    .map(([key, value]) => ({ key, label: key, value: formatAnyValue(value) }))

  return [...groups, { title: 'Outros', rows: otherRows }]
    .map((group) => ({ ...group, rows: group.rows.filter((row) => row.value) }))
    .filter((group) => group.rows.length > 0)
}
