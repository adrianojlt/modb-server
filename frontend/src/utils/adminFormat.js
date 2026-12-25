const numberFormatter = new Intl.NumberFormat('pt-PT')
const percentFormatter = new Intl.NumberFormat('pt-PT', {
  minimumFractionDigits: 1,
  maximumFractionDigits: 1,
})
const dateTimeFormatter = new Intl.DateTimeFormat('pt-PT', {
  day: '2-digit',
  month: '2-digit',
  year: 'numeric',
  hour: '2-digit',
  minute: '2-digit',
})
const dateTimeWithSecondsFormatter = new Intl.DateTimeFormat('pt-PT', {
  day: '2-digit',
  month: '2-digit',
  year: 'numeric',
  hour: '2-digit',
  minute: '2-digit',
  second: '2-digit',
})

export function formatNumber(value) {
  if (typeof value !== 'number' || Number.isNaN(value)) {
    return '0'
  }
  return numberFormatter.format(value)
}

export function formatPercent(value) {
  if (typeof value !== 'number' || Number.isNaN(value)) {
    return '0,0%'
  }
  return `${percentFormatter.format(value)}%`
}

export function formatDateTime(isoString, includeSeconds = false) {
  if (!isoString) {
    return '-'
  }
  const date = new Date(isoString)
  if (Number.isNaN(date.getTime())) {
    return '-'
  }
  return includeSeconds
    ? dateTimeWithSecondsFormatter.format(date)
    : dateTimeFormatter.format(date)
}

export function formatRelativeTime(isoString) {
  if (!isoString) {
    return 'Nunca'
  }
  const date = new Date(isoString)
  const timestamp = date.getTime()
  if (Number.isNaN(timestamp)) {
    return '-'
  }

  const diffSeconds = Math.floor((Date.now() - timestamp) / 1000)
  if (diffSeconds < 0) {
    return formatDateTime(isoString)
  }
  if (diffSeconds < 60) {
    return 'agora mesmo'
  }
  const diffMinutes = Math.floor(diffSeconds / 60)
  if (diffMinutes < 60) {
    return `há ${diffMinutes} min`
  }
  const diffHours = Math.floor(diffMinutes / 60)
  if (diffHours < 24) {
    return `há ${diffHours} h`
  }
  const diffDays = Math.floor(diffHours / 24)
  if (diffDays < 30) {
    return diffDays === 1 ? 'há 1 dia' : `há ${diffDays} dias`
  }
  return formatDateTime(isoString)
}

export function formatShortDate(dateString) {
  if (!dateString || typeof dateString !== 'string') {
    return '-'
  }
  const parts = dateString.split('-')
  if (parts.length !== 3) {
    return dateString
  }
  return `${parts[2]}/${parts[1]}`
}

export function formatDeviceType(deviceType) {
  if (!deviceType) {
    return 'Desconhecido'
  }
  const normalized = String(deviceType).toLowerCase()
  if (normalized === 'tv' || normalized === 'android_tv') {
    return 'TV'
  }
  if (normalized === 'phone' || normalized === 'mobile' || normalized === 'android') {
    return 'Telemóvel'
  }
  if (normalized === 'web') {
    return 'Web'
  }
  if (normalized === 'unknown') {
    return 'Desconhecido'
  }
  return deviceType
}

export function getHealthTone(successRate) {
  const rate = typeof successRate === 'number' ? successRate : 0

  if (rate < 70) {
    return {
      status: 'critical',
      label: 'Crítico',
      textClass: 'text-danger',
      barClass: 'bg-danger',
      badgeClass: 'border-danger/30 bg-danger/15 text-danger',
      rowTintClass: 'bg-danger/[0.04]',
    }
  }

  if (rate < 85) {
    return {
      status: 'warning',
      label: 'Atenção',
      textClass: 'text-warning',
      barClass: 'bg-warning',
      badgeClass: 'border-warning/30 bg-warning/15 text-warning',
      rowTintClass: 'bg-warning/[0.04]',
    }
  }

  return {
    status: 'healthy',
    label: 'Saudável',
    textClass: 'text-success',
    barClass: 'bg-success',
    badgeClass: 'border-success/30 bg-success/15 text-success',
    rowTintClass: '',
  }
}

export function getOutcomeBadgeClass(outcome) {
  const normalized = String(outcome || '').toLowerCase()
  if (normalized === 'error') {
    return 'border-danger/30 bg-danger/15 text-danger'
  }
  if (normalized === 'fallback') {
    return 'border-warning/30 bg-warning/15 text-warning'
  }
  if (normalized === 'ok') {
    return 'border-success/30 bg-success/15 text-success'
  }
  return 'border-border-strong bg-surface-elevated text-text-muted'
}

export function truncateId(value, maxLength = 12) {
  if (!value) {
    return '-'
  }
  const text = String(value)
  if (text.length <= maxLength) {
    return text
  }
  return `${text.slice(0, maxLength)}...`
}

export function getInstallPath(installId) {
  return `/admin/installs/${encodeURIComponent(installId)}`
}
