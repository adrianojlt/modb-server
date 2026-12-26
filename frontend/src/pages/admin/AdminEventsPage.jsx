import { Fragment, useEffect, useMemo, useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { apiClient } from '../../api/client.js'
import InstallLink from '../../components/admin/InstallLink.jsx'
import Spinner from '../../components/Spinner.jsx'
import {
  formatDateTime,
  formatDeviceType,
  formatNumber,
  getOutcomeBadgeClass,
  truncateId,
} from '../../utils/adminFormat.js'

const PAGE_SIZE = 50
const DEFAULT_DAYS = '7'

const EVENT_TYPE_OPTIONS = [
  'app_open',
  'install_info',
  'vod_play_ok',
  'vod_play_error',
  'vod_play_fallback',
  'tv_play_ok',
  'tv_play_error',
]

const OUTCOME_OPTIONS = [
  { value: 'error', label: 'Erro (error)' },
  { value: 'ok', label: 'OK (ok)' },
  { value: 'fallback', label: 'Fallback (fallback)' },
  { value: 'info', label: 'Info (info)' },
]

const DEVICE_TYPE_OPTIONS = [
  { value: 'tv', label: 'TV' },
  { value: 'phone', label: 'Telemóvel' },
  { value: 'unknown', label: 'Desconhecido' },
]

const DAYS_OPTIONS = [
  { value: '1', label: 'Últimas 24h' },
  { value: '7', label: 'Últimos 7 dias' },
  { value: '30', label: 'Últimos 30 dias' },
  { value: '90', label: 'Últimos 90 dias' },
]

function parsePositiveInt(value, fallback) {
  const parsed = Number.parseInt(value ?? '', 10)
  return Number.isFinite(parsed) && parsed >= 0 ? parsed : fallback
}

function normalizeDays(rawDays) {
  const parsed = Number.parseInt(rawDays ?? '', 10)
  if (!Number.isFinite(parsed) || parsed < 1) {
    return DEFAULT_DAYS
  }
  return String(Math.min(90, Math.max(1, parsed)))
}

const IMDB_ID_PATTERN = /^tt\d+$/

function DeviceIcon({ deviceType }) {
  const label = formatDeviceType(deviceType)

  if (deviceType !== 'tv' && deviceType !== 'phone') {
    return <span title={label}>-</span>
  }

  return (
    <svg className="h-4 w-4" viewBox="0 0 24 24" fill="none" role="img" aria-label={label}>
      <title>{label}</title>
      {deviceType === 'tv' ? (
        <>
          <rect x="3" y="4" width="18" height="13" rx="2" stroke="currentColor" strokeWidth="2" />
          <path d="M8 21h8M12 17v4" stroke="currentColor" strokeWidth="2" strokeLinecap="round" />
        </>
      ) : (
        <>
          <rect x="7" y="3" width="10" height="18" rx="2" stroke="currentColor" strokeWidth="2" />
          <path d="M11 17.5h2" stroke="currentColor" strokeWidth="2" strokeLinecap="round" />
        </>
      )}
    </svg>
  )
}

// `meta` comes from a public endpoint, so any field can have any JSON type.
function getMetaText(meta, key) {
  const value = meta?.[key]
  return typeof value === 'string' ? value.trim() : ''
}

/** The TV channel, or the movie or series: its title when the app sends one, otherwise its IMDb id. */
function EventContent({ eventType, meta }) {
  if (eventType.startsWith('tv_play_')) {
    return getMetaText(meta, 'channelName') || '-'
  }
  if (!eventType.startsWith('vod_play_')) {
    return '-'
  }

  const imdbId = getMetaText(meta, 'imdbId')
  const name = getMetaText(meta, 'title') || imdbId
  if (!IMDB_ID_PATTERN.test(imdbId)) {
    return name || '-'
  }

  return (
    <a
      href={`https://www.imdb.com/title/${imdbId}/`}
      target="_blank"
      rel="noreferrer"
      title={name}
      // The row has its own click action.
      onClick={(event) => event.stopPropagation()}
      className="hover:text-accent hover:underline"
    >
      {name}
    </a>
  )
}

export default function AdminEventsPage() {
  const [searchParams, setSearchParams] = useSearchParams()

  const eventType = searchParams.get('eventType') || ''
  const outcome = searchParams.get('outcome') || ''
  const target = searchParams.get('target') || ''
  const appVersion = searchParams.get('appVersion') || ''
  const deviceType = searchParams.get('deviceType') || ''
  const installId = searchParams.get('installId') || ''
  const includeDebug = searchParams.get('includeDebug') === 'true'
  // The API always returns debug events when filtering by install or version.
  const debugAlwaysShown = Boolean(installId || appVersion)
  const days = normalizeDays(searchParams.get('days'))
  const page = parsePositiveInt(searchParams.get('page'), 0)

  const [targetInput, setTargetInput] = useState(target)
  const [appVersionInput, setAppVersionInput] = useState(appVersion)
  const [refreshTick, setRefreshTick] = useState(0)
  const [expandedId, setExpandedId] = useState(null)

  const [data, setData] = useState(null)
  const [loading, setLoading] = useState(true)
  const [errorMessage, setErrorMessage] = useState('')

  useEffect(() => {
    setTargetInput(target)
  }, [target])

  useEffect(() => {
    setAppVersionInput(appVersion)
  }, [appVersion])

  // Debounce text inputs into URL params so typing filters smoothly without flooding requests.
  useEffect(() => {
    const trimmedTarget = targetInput.trim()
    const trimmedVersion = appVersionInput.trim()

    if (trimmedTarget === target && trimmedVersion === appVersion) {
      return undefined
    }

    const timer = window.setTimeout(() => {
      const next = new URLSearchParams(searchParams)
      if (trimmedTarget) {
        next.set('target', trimmedTarget)
      } else {
        next.delete('target')
      }
      if (trimmedVersion) {
        next.set('appVersion', trimmedVersion)
      } else {
        next.delete('appVersion')
      }
      next.delete('page')
      setSearchParams(next, { replace: true })
    }, 350)

    return () => window.clearTimeout(timer)
  }, [targetInput, appVersionInput, target, appVersion, searchParams, setSearchParams])

  const queryString = useMemo(() => {
    const params = new URLSearchParams()
    if (eventType) params.set('eventType', eventType)
    if (outcome) params.set('outcome', outcome)
    if (target) params.set('target', target)
    if (appVersion) params.set('appVersion', appVersion)
    if (deviceType) params.set('deviceType', deviceType)
    if (installId) params.set('installId', installId)
    if (includeDebug) params.set('includeDebug', 'true')
    params.set('days', days)
    params.set('page', String(page))
    params.set('size', String(PAGE_SIZE))
    return params.toString()
  }, [eventType, outcome, target, appVersion, deviceType, installId, includeDebug, days, page])

  useEffect(() => {
    let cancelled = false
    const controller = new AbortController()
    setLoading(true)
    setErrorMessage('')

    apiClient
      .get(`/admin/events?${queryString}`, { signal: controller.signal })
      .then((response) => {
        if (!cancelled) {
          setData(response)
          setExpandedId(null)
        }
      })
      .catch((error) => {
        if (cancelled || error?.name === 'AbortError') {
          return
        }
        setErrorMessage(
          error?.message || 'Não foi possível carregar a lista de eventos.',
        )
      })
      .finally(() => {
        if (!cancelled) {
          setLoading(false)
        }
      })

    return () => {
      cancelled = true
      controller.abort()
    }
  }, [queryString, refreshTick])

  const updateFilter = (key, value) => {
    const next = new URLSearchParams(searchParams)
    if (value) {
      next.set(key, value)
    } else {
      next.delete(key)
    }
    if (key !== 'page') {
      next.delete('page')
    }
    setSearchParams(next)
  }

  const handleApplyTextFilters = (event) => {
    event.preventDefault()
    const next = new URLSearchParams(searchParams)
    const trimmedTarget = targetInput.trim()
    const trimmedVersion = appVersionInput.trim()

    if (trimmedTarget) next.set('target', trimmedTarget)
    else next.delete('target')

    if (trimmedVersion) next.set('appVersion', trimmedVersion)
    else next.delete('appVersion')

    next.delete('page')
    setSearchParams(next)
  }

  const handleClearFilters = () => {
    setTargetInput('')
    setAppVersionInput('')
    setSearchParams({ days: DEFAULT_DAYS })
  }

  const hasActiveFilters = Boolean(
    eventType ||
      outcome ||
      target ||
      appVersion ||
      deviceType ||
      installId ||
      includeDebug ||
      days !== DEFAULT_DAYS,
  )

  const eventTypeOptions = useMemo(() => {
    if (!eventType || EVENT_TYPE_OPTIONS.includes(eventType)) {
      return EVENT_TYPE_OPTIONS
    }
    return [eventType, ...EVENT_TYPE_OPTIONS]
  }, [eventType])

  const daysOptions = useMemo(() => {
    if (DAYS_OPTIONS.some((opt) => opt.value === days)) {
      return DAYS_OPTIONS
    }
    return [{ value: days, label: `Últimos ${days} dias` }, ...DAYS_OPTIONS]
  }, [days])

  const items = data?.items ?? []
  const currentPage = data?.page ?? page
  const totalPages = data?.totalPages ?? 0
  const totalElements = data?.totalElements ?? 0
  const rangeStart = totalElements === 0 ? 0 : currentPage * PAGE_SIZE + 1
  const rangeEnd = Math.min(totalElements, (currentPage + 1) * PAGE_SIZE)

  const goToPage = (nextPage) => {
    const clamped = Math.max(0, nextPage)
    const next = new URLSearchParams(searchParams)
    if (clamped === 0) {
      next.delete('page')
    } else {
      next.set('page', String(clamped))
    }
    setSearchParams(next)
  }

  return (
    <div className="space-y-6">
      {/* Page header */}
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-text">Eventos e Erros</h1>
          <p className="mt-1 text-sm text-text-muted">
            Telemetria detalhada de reproduções e erros. Clica numa linha para inspecionar os metadados JSON.
          </p>
        </div>

        <div className="flex items-center gap-2">
          {hasActiveFilters && (
            <button
              type="button"
              onClick={handleClearFilters}
              className="cursor-pointer rounded-xl border border-border px-3.5 py-2 text-xs font-medium text-text-muted transition-colors hover:border-border-strong hover:text-text"
            >
              Limpar filtros
            </button>
          )}
          <button
            type="button"
            onClick={() => setRefreshTick((tick) => tick + 1)}
            disabled={loading}
            className="inline-flex cursor-pointer items-center gap-2 rounded-xl border border-border bg-surface px-3.5 py-2 text-xs font-medium text-text transition-colors hover:border-border-strong hover:bg-surface-elevated disabled:cursor-not-allowed disabled:opacity-60"
          >
            <svg
              className={`h-4 w-4 ${loading ? 'animate-spin' : ''}`}
              viewBox="0 0 24 24"
              fill="none"
              aria-hidden="true"
            >
              <path
                d="M20 12a8 8 0 1 1-2.34-5.66L20 8.5M20 4v4.5h-4.5"
                stroke="currentColor"
                strokeWidth="2"
                strokeLinecap="round"
                strokeLinejoin="round"
              />
            </svg>
            <span>Atualizar</span>
          </button>
        </div>
      </div>

      {/* Filters bar */}
      <form
        onSubmit={handleApplyTextFilters}
        className="grid grid-cols-1 gap-3 rounded-2xl border border-border bg-surface p-4 sm:grid-cols-2 lg:grid-cols-6"
      >
        <label className="flex flex-col gap-1.5">
          <span className="text-[11px] font-semibold uppercase tracking-wider text-text-subtle">
            Evento
          </span>
          <select
            value={eventType}
            onChange={(event) => updateFilter('eventType', event.target.value)}
            className="rounded-xl border border-border bg-canvas px-3 py-2 text-xs text-text focus:border-accent focus:outline-none"
          >
            <option value="">Todos</option>
            {eventTypeOptions.map((option) => (
              <option key={option} value={option}>
                {option}
              </option>
            ))}
          </select>
        </label>

        <label className="flex flex-col gap-1.5">
          <span className="text-[11px] font-semibold uppercase tracking-wider text-text-subtle">
            Estado
          </span>
          <select
            value={outcome}
            onChange={(event) => updateFilter('outcome', event.target.value)}
            className="rounded-xl border border-border bg-canvas px-3 py-2 text-xs text-text focus:border-accent focus:outline-none"
          >
            <option value="">Todos</option>
            {OUTCOME_OPTIONS.map((option) => (
              <option key={option.value} value={option.value}>
                {option.label}
              </option>
            ))}
          </select>
        </label>

        <label className="flex flex-col gap-1.5">
          <span className="text-[11px] font-semibold uppercase tracking-wider text-text-subtle">
            Alvo (target)
          </span>
          <input
            type="text"
            value={targetInput}
            onChange={(event) => setTargetInput(event.target.value)}
            placeholder="vidsrc, rtp1..."
            className="rounded-xl border border-border bg-canvas px-3 py-2 text-xs text-text placeholder:text-text-subtle focus:border-accent focus:outline-none"
          />
        </label>

        <label className="flex flex-col gap-1.5">
          <span className="text-[11px] font-semibold uppercase tracking-wider text-text-subtle">
            Versão da app
          </span>
          <input
            type="text"
            value={appVersionInput}
            onChange={(event) => setAppVersionInput(event.target.value)}
            placeholder="ex. 1.2.0"
            className="rounded-xl border border-border bg-canvas px-3 py-2 text-xs text-text placeholder:text-text-subtle focus:border-accent focus:outline-none"
          />
        </label>

        <label className="flex flex-col gap-1.5">
          <span className="text-[11px] font-semibold uppercase tracking-wider text-text-subtle">
            Dispositivo
          </span>
          <select
            value={deviceType}
            onChange={(event) => updateFilter('deviceType', event.target.value)}
            className="rounded-xl border border-border bg-canvas px-3 py-2 text-xs text-text focus:border-accent focus:outline-none"
          >
            <option value="">Todos</option>
            {DEVICE_TYPE_OPTIONS.map((option) => (
              <option key={option.value} value={option.value}>
                {option.label}
              </option>
            ))}
          </select>
        </label>

        <label className="flex flex-col gap-1.5">
          <span className="text-[11px] font-semibold uppercase tracking-wider text-text-subtle">
            Período
          </span>
          <select
            value={days}
            onChange={(event) => updateFilter('days', event.target.value)}
            className="rounded-xl border border-border bg-canvas px-3 py-2 text-xs text-text focus:border-accent focus:outline-none"
          >
            {daysOptions.map((option) => (
              <option key={option.value} value={option.value}>
                {option.label}
              </option>
            ))}
          </select>
        </label>

        <label
          className={`inline-flex items-center gap-2 justify-self-start text-xs text-text-muted sm:col-span-2 lg:col-span-6 ${
            debugAlwaysShown ? 'cursor-not-allowed opacity-60' : 'cursor-pointer'
          }`}
        >
          <input
            type="checkbox"
            checked={includeDebug || debugAlwaysShown}
            disabled={debugAlwaysShown}
            onChange={(event) => updateFilter('includeDebug', event.target.checked ? 'true' : '')}
            className="h-4 w-4 accent-accent"
          />
          <span>Mostrar eventos da versão debug</span>
        </label>

        {installId && (
          <p className="text-xs text-text-muted sm:col-span-2 lg:col-span-6">
            Só eventos da instalação{' '}
            <span className="break-all font-mono text-accent">{installId}</span>
          </p>
        )}
      </form>

      {/* Error banner */}
      {errorMessage && (
        <div
          role="alert"
          className="flex flex-col gap-3 rounded-2xl border border-danger/30 bg-danger/10 p-4 sm:flex-row sm:items-center sm:justify-between"
        >
          <p className="text-sm text-danger">{errorMessage}</p>
          <button
            type="button"
            onClick={() => setRefreshTick((tick) => tick + 1)}
            className="shrink-0 cursor-pointer rounded-lg border border-danger/40 bg-canvas px-3 py-1.5 text-xs font-semibold text-danger transition-colors hover:bg-danger/15"
          >
            Tentar novamente
          </button>
        </div>
      )}

      {/* Results table */}
      <section className="overflow-hidden rounded-2xl border border-border bg-surface">
        {loading && !data ? (
          <div className="flex flex-col items-center justify-center gap-3 py-16">
            <Spinner className="h-7 w-7 text-accent" />
            <p className="text-sm text-text-muted">A carregar eventos...</p>
          </div>
        ) : items.length === 0 ? (
          <div className="px-6 py-14 text-center">
            <p className="text-sm font-medium text-text">
              Sem eventos para os filtros selecionados.
            </p>
            <p className="mt-1 text-xs text-text-muted">
              Experimenta alargar o período ou limpar os filtros ativos.
            </p>
          </div>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full min-w-[920px] border-collapse text-left text-xs">
              <thead>
                <tr className="border-b border-border bg-canvas/50 text-[11px] font-semibold uppercase tracking-wider text-text-subtle">
                  <th className="w-8 px-3 py-3" aria-label="Expandir" />
                  <th className="px-3 py-3">Data / Hora</th>
                  <th className="px-3 py-3">Evento</th>
                  <th className="px-3 py-3">Estado</th>
                  <th className="px-3 py-3">Alvo</th>
                  <th className="px-3 py-3">Canal / Título</th>
                  <th className="px-3 py-3">Dispositivo</th>
                  <th className="px-3 py-3">Versão</th>
                  <th className="px-3 py-3">Utilizador / Instalação</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-border/70">
                {items.map((item) => {
                  const isExpanded = expandedId === item.id
                  return (
                    <Fragment key={item.id}>
                      <tr
                        onClick={() => setExpandedId(isExpanded ? null : item.id)}
                        className={`cursor-pointer transition-colors hover:bg-surface-elevated ${
                          isExpanded ? 'bg-surface-elevated/80' : ''
                        }`}
                      >
                        <td className="px-3 py-3 text-text-subtle">
                          <svg
                            className={`h-4 w-4 transition-transform ${
                              isExpanded ? 'rotate-90 text-accent' : ''
                            }`}
                            viewBox="0 0 24 24"
                            fill="none"
                            aria-hidden="true"
                          >
                            <path
                              d="m9 6 6 6-6 6"
                              stroke="currentColor"
                              strokeWidth="2"
                              strokeLinecap="round"
                              strokeLinejoin="round"
                            />
                          </svg>
                        </td>
                        <td className="whitespace-nowrap px-3 py-3 tabular-nums text-text-muted">
                          {formatDateTime(item.createdAt, true)}
                        </td>
                        <td className="whitespace-nowrap px-3 py-3 font-mono font-medium text-text">
                          {item.eventType}
                        </td>
                        <td className="whitespace-nowrap px-3 py-3">
                          <span
                            className={`inline-flex rounded-full border px-2 py-0.5 text-[11px] font-semibold ${getOutcomeBadgeClass(
                              item.outcome,
                            )}`}
                          >
                            {item.outcome}
                          </span>
                        </td>
                        <td className="max-w-[200px] truncate px-3 py-3 font-mono text-text">
                          {item.target || '-'}
                        </td>
                        <td className="max-w-[200px] truncate px-3 py-3 text-text">
                          <EventContent eventType={item.eventType} meta={item.meta} />
                        </td>
                        <td className="whitespace-nowrap px-3 py-3 text-text-muted">
                          <DeviceIcon deviceType={item.deviceType} />
                        </td>
                        <td className="whitespace-nowrap px-3 py-3 font-mono text-text-muted">
                          {item.appVersion || '-'}
                        </td>
                        <td className="whitespace-nowrap px-3 py-3 text-text-muted">
                          <div className="flex items-center gap-2">
                            {item.userId != null && (
                              <span className="rounded bg-accent/15 px-1.5 py-0.5 font-mono text-[11px] font-medium text-accent">
                                #{item.userId}
                              </span>
                            )}
                            <InstallLink
                              installId={item.installId}
                              name={item.installName}
                              className="max-w-[200px] truncate"
                            />
                            {item.installName && !item.installConfirmed && (
                              <span className="font-mono text-[11px] text-text-subtle">
                                {truncateId(item.installId, 12)}
                              </span>
                            )}
                          </div>
                        </td>
                      </tr>

                      {isExpanded && (
                        <tr className="bg-canvas/70">
                          <td colSpan={9} className="px-4 py-4 sm:px-6">
                            <div className="space-y-4">
                              <div className="grid grid-cols-1 gap-3 text-xs sm:grid-cols-2 lg:grid-cols-4">
                                <div>
                                  <span className="block text-[10px] font-semibold uppercase tracking-wider text-text-subtle">
                                    ID do evento
                                  </span>
                                  <span className="mt-0.5 block font-mono text-text">
                                    {item.id}
                                  </span>
                                </div>
                                <div>
                                  <span className="block text-[10px] font-semibold uppercase tracking-wider text-text-subtle">
                                    Timestamp (ISO)
                                  </span>
                                  <span className="mt-0.5 block font-mono text-text">
                                    {item.createdAt || '-'}
                                  </span>
                                </div>
                                <div>
                                  <span className="block text-[10px] font-semibold uppercase tracking-wider text-text-subtle">
                                    Utilizador ID
                                  </span>
                                  <span className="mt-0.5 block font-mono text-text">
                                    {item.userId != null ? `#${item.userId}` : 'Anónimo'}
                                  </span>
                                </div>
                                <div>
                                  <span className="block text-[10px] font-semibold uppercase tracking-wider text-text-subtle">
                                    Install ID
                                  </span>
                                  <span className="mt-0.5 block break-all font-mono text-text">
                                    {item.installId || '-'}
                                  </span>
                                </div>
                              </div>

                              <div>
                                <span className="block text-[10px] font-semibold uppercase tracking-wider text-text-subtle">
                                  Metadados (meta JSON)
                                </span>
                                {item.meta != null ? (
                                  <pre className="mt-1.5 max-h-72 overflow-auto rounded-xl border border-border bg-surface p-3 font-mono text-xs leading-relaxed text-text">
                                    {JSON.stringify(item.meta, null, 2)}
                                  </pre>
                                ) : (
                                  <p className="mt-1.5 rounded-xl border border-dashed border-border bg-surface/50 px-3 py-2 text-xs text-text-subtle">
                                    Sem metadados adicionais (meta: null).
                                  </p>
                                )}
                              </div>
                            </div>
                          </td>
                        </tr>
                      )}
                    </Fragment>
                  )
                })}
              </tbody>
            </table>
          </div>
        )}

        {/* Pagination footer */}
        {data && totalElements > 0 && (
          <div className="flex flex-col gap-3 border-t border-border bg-canvas/40 px-4 py-3 text-xs text-text-muted sm:flex-row sm:items-center sm:justify-between">
            <span>
              A mostrar <strong className="text-text">{formatNumber(rangeStart)}</strong> -{' '}
              <strong className="text-text">{formatNumber(rangeEnd)}</strong> de{' '}
              <strong className="text-text">{formatNumber(totalElements)}</strong> eventos
            </span>

            <div className="flex items-center gap-2">
              <button
                type="button"
                disabled={currentPage <= 0 || loading}
                onClick={() => goToPage(currentPage - 1)}
                className="cursor-pointer rounded-lg border border-border bg-surface px-3 py-1.5 font-medium text-text transition-colors hover:border-border-strong disabled:cursor-not-allowed disabled:opacity-40"
              >
                Anterior
              </button>
              <span className="px-2 tabular-nums">
                Página {currentPage + 1} de {Math.max(1, totalPages)}
              </span>
              <button
                type="button"
                disabled={currentPage + 1 >= totalPages || loading}
                onClick={() => goToPage(currentPage + 1)}
                className="cursor-pointer rounded-lg border border-border bg-surface px-3 py-1.5 font-medium text-text transition-colors hover:border-border-strong disabled:cursor-not-allowed disabled:opacity-40"
              >
                Seguinte
              </button>
            </div>
          </div>
        )}
      </section>
    </div>
  )
}
