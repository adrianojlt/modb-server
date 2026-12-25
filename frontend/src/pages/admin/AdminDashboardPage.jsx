import { useEffect, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { apiClient } from '../../api/client.js'
import Spinner from '../../components/Spinner.jsx'
import {
  formatNumber,
  formatPercent,
  formatShortDate,
  getHealthTone,
} from '../../utils/adminFormat.js'

const PERIOD_OPTIONS = [
  { days: 1, label: '24h' },
  { days: 7, label: '7 dias' },
  { days: 30, label: '30 dias' },
]

const INSTALL_SCOPE_OPTIONS = [
  { confirmedOnly: true, label: 'Confirmadas' },
  { confirmedOnly: false, label: 'Todas' },
]

function RefreshIcon({ spinning }) {
  return (
    <svg
      className={`h-4 w-4 ${spinning ? 'animate-spin' : ''}`}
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
  )
}

function DailyActivityChart({ items }) {
  const maxEvents = items.reduce((max, item) => Math.max(max, item.totalEvents || 0), 0)
  const totalEvents = items.reduce((sum, item) => sum + (item.totalEvents || 0), 0)
  const totalErrors = items.reduce((sum, item) => sum + (item.errors || 0), 0)
  const labelInterval = items.length > 14 ? Math.ceil(items.length / 7) : 1

  return (
    <section className="rounded-2xl border border-border bg-surface p-5">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <h2 className="text-base font-semibold text-text">Atividade diária</h2>
          <p className="mt-0.5 text-xs text-text-muted">
            {formatNumber(totalEvents)} eventos no período ({formatNumber(totalErrors)} erros)
          </p>
        </div>

        <div className="flex items-center gap-4 text-xs text-text-muted">
          <span className="inline-flex items-center gap-1.5">
            <span className="h-2.5 w-2.5 rounded-sm bg-accent/80" />
            Eventos
          </span>
          <span className="inline-flex items-center gap-1.5">
            <span className="h-2.5 w-2.5 rounded-sm bg-danger" />
            Erros
          </span>
        </div>
      </div>

      {items.length === 0 || maxEvents === 0 ? (
        <div className="mt-6 rounded-xl border border-dashed border-border bg-canvas/50 px-4 py-8 text-center text-sm text-text-muted">
          Sem eventos registados neste período.
        </div>
      ) : (
        <div className="mt-5">
          <div className="flex h-36 items-end gap-1.5 sm:gap-2">
            {items.map((item) => {
              const totalPct = maxEvents > 0 ? Math.round((item.totalEvents / maxEvents) * 100) : 0
              const errorPct =
                item.totalEvents > 0 ? Math.round((item.errors / item.totalEvents) * 100) : 0
              const barHeight = item.totalEvents > 0 ? Math.max(totalPct, 4) : 0
              const tooltip = `${item.date}: ${formatNumber(item.totalEvents)} eventos, ${formatNumber(item.errors)} erros, ${formatNumber(item.activeInstalls)} instalações ativas`

              return (
                <div
                  key={item.date}
                  title={tooltip}
                  className="group flex h-full min-w-0 flex-1 flex-col items-center justify-end"
                >
                  <div className="flex h-full w-full items-end justify-center">
                    <div
                      style={{ height: `${barHeight}%` }}
                      className="relative w-full max-w-8 overflow-hidden rounded-t-md bg-accent/75 transition-colors group-hover:bg-accent"
                    >
                      {item.errors > 0 && (
                        <div
                          style={{ height: `${Math.max(errorPct, 8)}%` }}
                          className="absolute inset-x-0 bottom-0 bg-danger"
                        />
                      )}
                    </div>
                  </div>
                </div>
              )
            })}
          </div>

          <div className="mt-2 flex items-center gap-1.5 sm:gap-2">
            {items.map((item, index) => {
              const showLabel =
                index === 0 || index === items.length - 1 || index % labelInterval === 0
              return (
                <div
                  key={item.date}
                  className="min-w-0 flex-1 truncate text-center text-[10px] text-text-subtle"
                >
                  {showLabel ? formatShortDate(item.date) : ''}
                </div>
              )
            })}
          </div>
        </div>
      )}
    </section>
  )
}

export default function AdminDashboardPage() {
  const navigate = useNavigate()
  const [days, setDays] = useState(7)
  const [confirmedOnly, setConfirmedOnly] = useState(true)
  const [refreshTick, setRefreshTick] = useState(0)
  const [overview, setOverview] = useState(null)
  const [loading, setLoading] = useState(true)
  const [errorMessage, setErrorMessage] = useState('')

  useEffect(() => {
    let cancelled = false
    const controller = new AbortController()
    setLoading(true)
    setErrorMessage('')

    apiClient
      .get(`/admin/overview?days=${days}&confirmedOnly=${confirmedOnly}`, {
        signal: controller.signal,
      })
      .then((data) => {
        if (!cancelled) {
          setOverview(data)
        }
      })
      .catch((error) => {
        if (cancelled || error?.name === 'AbortError') {
          return
        }
        setErrorMessage(
          error?.message || 'Não foi possível carregar os dados do dashboard.',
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
  }, [days, confirmedOnly, refreshTick])

  const selectedPeriodLabel =
    PERIOD_OPTIONS.find((option) => option.days === days)?.label || `${days} dias`

  const deviceBreakdown = overview?.deviceBreakdown ?? { tv: 0, phone: 0, unknown: 0 }
  const totalDeviceInstalls =
    (deviceBreakdown.tv || 0) + (deviceBreakdown.phone || 0) + (deviceBreakdown.unknown || 0)
  const tvPct =
    totalDeviceInstalls > 0 ? Math.round((deviceBreakdown.tv / totalDeviceInstalls) * 100) : 0
  const phonePct =
    totalDeviceInstalls > 0 ? Math.round((deviceBreakdown.phone / totalDeviceInstalls) * 100) : 0
  const unknownPct =
    totalDeviceInstalls > 0 ? Math.max(0, 100 - tvPct - phonePct) : 0

  const syncedUsersPct =
    overview && overview.totalUsers > 0
      ? formatPercent((overview.syncedUsers / overview.totalUsers) * 100)
      : '0,0%'

  const versionBreakdown = overview?.versionBreakdown ?? []
  const maxVersionInstalls = versionBreakdown.reduce(
    (max, item) => Math.max(max, item.installs || 0),
    0,
  )
  const totalVersionInstalls = versionBreakdown.reduce(
    (sum, item) => sum + (item.installs || 0),
    0,
  )

  const unconfirmedInstalls = overview?.unconfirmedInstalls ?? 0
  const vodHealth = overview?.vodHealth ?? []
  const tvHealth = overview?.tvHealth ?? []
  const dailyActivity = overview?.dailyActivity ?? []

  const openVodEvents = (target) => {
    const params = new URLSearchParams({
      target,
      days: String(days),
    })
    navigate(`/admin/events?${params.toString()}`)
  }

  const openTvEvents = (item) => {
    const params = new URLSearchParams({
      target: item.target,
      days: String(days),
    })
    if (item.error > 0) {
      params.set('eventType', 'tv_play_error')
    }
    navigate(`/admin/events?${params.toString()}`)
  }

  return (
    <div className="space-y-6">
      {/* Header and controls */}
      <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-text">Dashboard</h1>
          <p className="mt-1 text-sm text-text-muted">
            Estado das fontes VOD, canais TV, versões da app e atividade de utilizadores.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <div
            className="inline-flex rounded-xl border border-border bg-surface p-1"
            role="group"
            aria-label="Selecionar instalações"
          >
            {INSTALL_SCOPE_OPTIONS.map((option) => {
              const active = option.confirmedOnly === confirmedOnly
              return (
                <button
                  key={option.label}
                  type="button"
                  aria-pressed={active}
                  onClick={() => setConfirmedOnly(option.confirmedOnly)}
                  className={`cursor-pointer rounded-lg px-3 py-1.5 text-xs font-semibold transition-colors ${
                    active
                      ? 'bg-accent text-on-accent'
                      : 'text-text-muted hover:text-text'
                  }`}
                >
                  {option.label}
                </button>
              )
            })}
          </div>

          <div
            className="inline-flex rounded-xl border border-border bg-surface p-1"
            role="group"
            aria-label="Selecionar período"
          >
            {PERIOD_OPTIONS.map((option) => {
              const active = option.days === days
              return (
                <button
                  key={option.days}
                  type="button"
                  onClick={() => setDays(option.days)}
                  className={`cursor-pointer rounded-lg px-3 py-1.5 text-xs font-semibold transition-colors ${
                    active
                      ? 'bg-accent text-on-accent'
                      : 'text-text-muted hover:text-text'
                  }`}
                >
                  {option.label}
                </button>
              )
            })}
          </div>

          <button
            type="button"
            onClick={() => setRefreshTick((tick) => tick + 1)}
            disabled={loading}
            className="inline-flex cursor-pointer items-center gap-2 rounded-xl border border-border bg-surface px-3.5 py-2 text-xs font-medium text-text transition-colors hover:border-border-strong hover:bg-surface-elevated disabled:cursor-not-allowed disabled:opacity-60"
          >
            <RefreshIcon spinning={loading} />
            <span>Atualizar</span>
          </button>
        </div>
      </div>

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

      {/* Installs waiting for confirmation */}
      {unconfirmedInstalls > 0 && (
        <div className="rounded-2xl border border-warning/30 bg-warning/10 p-4 text-sm text-text-muted">
          <Link
            to="/admin/installs?status=unconfirmed"
            className="font-semibold text-warning hover:underline"
          >
            {formatNumber(unconfirmedInstalls)}{' '}
            {unconfirmedInstalls === 1
              ? 'instalação por confirmar'
              : 'instalações por confirmar'}
          </Link>
          {confirmedOnly && <span>. Não entram nos números abaixo.</span>}
        </div>
      )}

      {/* Initial loading state */}
      {loading && !overview ? (
        <div className="flex flex-col items-center justify-center gap-3 rounded-2xl border border-border bg-surface py-16">
          <Spinner className="h-7 w-7 text-accent" />
          <p className="text-sm text-text-muted">A carregar métricas do backoffice...</p>
        </div>
      ) : overview ? (
        <>
          {/* KPI Cards */}
          <section className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
            <div className="rounded-2xl border border-border bg-surface p-5">
              <p className="text-xs font-medium uppercase tracking-wider text-text-muted">
                Instalações ativas (24h)
              </p>
              <p className="mt-2 text-3xl font-bold tracking-tight text-text">
                {formatNumber(overview.activeInstalls24h)}
              </p>
              <p className="mt-1.5 text-xs text-text-subtle">
                Instalações únicas nas últimas 24 horas
              </p>
            </div>

            <div className="rounded-2xl border border-border bg-surface p-5">
              <p className="text-xs font-medium uppercase tracking-wider text-text-muted">
                Instalações ({selectedPeriodLabel})
              </p>
              <p className="mt-2 text-3xl font-bold tracking-tight text-accent">
                {formatNumber(overview.activeInstallsPeriod)}
              </p>
              <p className="mt-1.5 text-xs text-text-subtle">
                Ativas no período selecionado
              </p>
            </div>

            <div className="rounded-2xl border border-border bg-surface p-5">
              <p className="text-xs font-medium uppercase tracking-wider text-text-muted">
                Utilizadores registados
              </p>
              <p className="mt-2 text-3xl font-bold tracking-tight text-text">
                {formatNumber(overview.totalUsers)}
              </p>
              <p className="mt-1.5 text-xs text-text-subtle">
                <span className="font-medium text-success">
                  {formatNumber(overview.syncedUsers)}
                </span>{' '}
                com sync ativo ({syncedUsersPct})
              </p>
            </div>

            <div className="rounded-2xl border border-border bg-surface p-5">
              <p className="text-xs font-medium uppercase tracking-wider text-text-muted">
                TV vs Telemóvel
              </p>
              <div className="mt-2 flex items-baseline gap-2">
                <span className="text-2xl font-bold tracking-tight text-text">
                  {formatNumber(deviceBreakdown.tv)}
                </span>
                <span className="text-xs font-medium text-accent">TV</span>
                <span className="text-text-subtle">/</span>
                <span className="text-2xl font-bold tracking-tight text-text">
                  {formatNumber(deviceBreakdown.phone)}
                </span>
                <span className="text-xs font-medium text-sky-400">Telemóvel</span>
              </div>

              {totalDeviceInstalls > 0 ? (
                <>
                  <div className="mt-3 flex h-2 w-full overflow-hidden rounded-full bg-canvas">
                    {tvPct > 0 && (
                      <div style={{ width: `${tvPct}%` }} className="bg-accent" />
                    )}
                    {phonePct > 0 && (
                      <div style={{ width: `${phonePct}%` }} className="bg-sky-400" />
                    )}
                    {unknownPct > 0 && (
                      <div style={{ width: `${unknownPct}%` }} className="bg-border-strong" />
                    )}
                  </div>
                  <p className="mt-1.5 text-xs text-text-subtle">
                    {tvPct}% TV, {phonePct}% telemóvel
                    {deviceBreakdown.unknown > 0
                      ? `, ${formatNumber(deviceBreakdown.unknown)} outro`
                      : ''}
                  </p>
                </>
              ) : (
                <p className="mt-2 text-xs text-text-subtle">
                  Sem instalações neste período
                </p>
              )}
            </div>
          </section>

          {/* Daily Activity */}
          <DailyActivityChart items={dailyActivity} />

          {/* VOD Health */}
          <section className="rounded-2xl border border-border bg-surface p-5">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div>
                <h2 className="text-base font-semibold text-text">Saúde VOD</h2>
                <p className="mt-0.5 text-xs text-text-muted">
                  Taxa de sucesso por fonte ({selectedPeriodLabel}). Clica numa linha para ver os eventos.
                </p>
              </div>
              <div className="flex items-center gap-3 text-[11px] text-text-muted">
                <span className="inline-flex items-center gap-1">
                  <span className="h-2 w-2 rounded-full bg-success" />
                  &ge; 85%
                </span>
                <span className="inline-flex items-center gap-1">
                  <span className="h-2 w-2 rounded-full bg-warning" />
                  70% - 85%
                </span>
                <span className="inline-flex items-center gap-1">
                  <span className="h-2 w-2 rounded-full bg-danger" />
                  &lt; 70%
                </span>
              </div>
            </div>

            {vodHealth.length === 0 ? (
              <div className="mt-4 rounded-xl border border-dashed border-border bg-canvas/50 px-4 py-8 text-center text-sm text-text-muted">
                Sem eventos de reprodução VOD neste período.
              </div>
            ) : (
              <div className="mt-4 overflow-x-auto">
                <table className="w-full min-w-[600px] border-collapse text-left text-sm">
                  <thead>
                    <tr className="border-b border-border text-xs font-semibold uppercase tracking-wider text-text-subtle">
                      <th className="py-2.5 pr-4">Fonte</th>
                      <th className="px-3 py-2.5 text-right">OK</th>
                      <th className="px-3 py-2.5 text-right">Erros</th>
                      <th className="px-3 py-2.5 text-right">Fallbacks</th>
                      <th className="px-3 py-2.5 text-right">Total</th>
                      <th className="w-52 py-2.5 pl-4">Taxa de sucesso</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-border/70">
                    {vodHealth.map((item) => {
                      const tone = getHealthTone(item.successRate)
                      return (
                        <tr
                          key={item.target}
                          onClick={() => openVodEvents(item.target)}
                          className={`cursor-pointer transition-colors hover:bg-surface-elevated ${tone.rowTintClass}`}
                        >
                          <td className="py-3 pr-4">
                            <button
                              type="button"
                              onClick={(event) => {
                                event.stopPropagation()
                                openVodEvents(item.target)
                              }}
                              className="cursor-pointer font-mono text-sm font-semibold text-text hover:text-accent"
                            >
                              {item.target}
                            </button>
                          </td>
                          <td className="px-3 py-3 text-right tabular-nums text-success">
                            {formatNumber(item.ok)}
                          </td>
                          <td className="px-3 py-3 text-right tabular-nums text-danger">
                            {formatNumber(item.error)}
                          </td>
                          <td className="px-3 py-3 text-right tabular-nums text-warning">
                            {formatNumber(item.fallback)}
                          </td>
                          <td className="px-3 py-3 text-right tabular-nums font-medium text-text">
                            {formatNumber(item.total)}
                          </td>
                          <td className="py-3 pl-4">
                            <div className="flex items-center gap-3">
                              <div className="h-2 flex-1 overflow-hidden rounded-full bg-canvas">
                                <div
                                  style={{
                                    width: `${Math.min(100, Math.max(0, item.successRate))}%`,
                                  }}
                                  className={`h-full rounded-full ${tone.barClass}`}
                                />
                              </div>
                              <span
                                className={`inline-flex w-16 justify-center rounded-full border px-2 py-0.5 text-xs font-semibold tabular-nums ${tone.badgeClass}`}
                              >
                                {formatPercent(item.successRate)}
                              </span>
                            </div>
                          </td>
                        </tr>
                      )
                    })}
                  </tbody>
                </table>
              </div>
            )}
          </section>

          {/* Bottom grid: TV failures + App versions */}
          <div className="grid grid-cols-1 gap-6 lg:grid-cols-3">
            {/* Failing TV channels */}
            <section className="rounded-2xl border border-border bg-surface p-5 lg:col-span-2">
              <div>
                <h2 className="text-base font-semibold text-text">
                  Canais TV com mais falhas
                </h2>
                <p className="mt-0.5 text-xs text-text-muted">
                  Ordenados por número de erros ({selectedPeriodLabel}). Clica num canal para filtrar em Eventos.
                </p>
              </div>

              {tvHealth.length === 0 ? (
                <div className="mt-4 rounded-xl border border-dashed border-border bg-canvas/50 px-4 py-8 text-center text-sm text-text-muted">
                  Sem eventos de canais TV neste período.
                </div>
              ) : (
                <div className="mt-4 overflow-x-auto">
                  <table className="w-full min-w-[480px] border-collapse text-left text-sm">
                    <thead>
                      <tr className="border-b border-border text-xs font-semibold uppercase tracking-wider text-text-subtle">
                        <th className="py-2.5 pr-4">Canal</th>
                        <th className="px-3 py-2.5 text-right">OK</th>
                        <th className="px-3 py-2.5 text-right">Erros</th>
                        <th className="px-3 py-2.5 text-right">Total</th>
                        <th className="py-2.5 pl-4 text-right">Sucesso</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-border/70">
                      {tvHealth.map((item) => {
                        const tone = getHealthTone(item.successRate)
                        const displayName = item.channelName || item.target
                        return (
                          <tr
                            key={item.target}
                            onClick={() => openTvEvents(item)}
                            className={`cursor-pointer transition-colors hover:bg-surface-elevated ${tone.rowTintClass}`}
                          >
                            <td className="py-3 pr-4">
                              <button
                                type="button"
                                onClick={(event) => {
                                  event.stopPropagation()
                                  openTvEvents(item)
                                }}
                                className="cursor-pointer text-left"
                              >
                                <span className="block font-medium text-text hover:text-accent">
                                  {displayName}
                                </span>
                                {item.channelName && item.channelName !== item.target && (
                                  <span className="block font-mono text-xs text-text-subtle">
                                    {item.target}
                                  </span>
                                )}
                              </button>
                            </td>
                            <td className="px-3 py-3 text-right tabular-nums text-success">
                              {formatNumber(item.ok)}
                            </td>
                            <td className="px-3 py-3 text-right tabular-nums font-semibold text-danger">
                              {formatNumber(item.error)}
                            </td>
                            <td className="px-3 py-3 text-right tabular-nums text-text">
                              {formatNumber(item.total)}
                            </td>
                            <td className="py-3 pl-4 text-right">
                              <span
                                className={`inline-flex rounded-full border px-2 py-0.5 text-xs font-semibold tabular-nums ${tone.badgeClass}`}
                              >
                                {formatPercent(item.successRate)}
                              </span>
                            </td>
                          </tr>
                        )
                      })}
                    </tbody>
                  </table>
                </div>
              )}
            </section>

            {/* App Versions */}
            <section className="rounded-2xl border border-border bg-surface p-5">
              <div>
                <h2 className="text-base font-semibold text-text">Versões da app</h2>
                <p className="mt-0.5 text-xs text-text-muted">
                  Distribuição de instalações ({selectedPeriodLabel})
                </p>
              </div>

              {versionBreakdown.length === 0 ? (
                <div className="mt-4 rounded-xl border border-dashed border-border bg-canvas/50 px-4 py-8 text-center text-sm text-text-muted">
                  Sem dados de versões neste período.
                </div>
              ) : (
                <div className="mt-4 space-y-3.5">
                  {versionBreakdown.map((item) => {
                    const barWidth =
                      maxVersionInstalls > 0
                        ? Math.max(4, Math.round((item.installs / maxVersionInstalls) * 100))
                        : 0
                    const share =
                      totalVersionInstalls > 0
                        ? (item.installs / totalVersionInstalls) * 100
                        : 0

                    return (
                      <div key={item.appVersion} className="space-y-1.5">
                        <div className="flex items-center justify-between gap-2 text-xs">
                          <span className="truncate font-mono font-semibold text-text">
                            {item.appVersion}
                          </span>
                          <span className="shrink-0 tabular-nums text-text-muted">
                            {formatNumber(item.installs)}{' '}
                            <span className="text-text-subtle">({formatPercent(share)})</span>
                          </span>
                        </div>
                        <div className="h-2 w-full overflow-hidden rounded-full bg-canvas">
                          <div
                            style={{ width: `${barWidth}%` }}
                            className="h-full rounded-full bg-accent"
                          />
                        </div>
                      </div>
                    )
                  })}
                </div>
              )}
            </section>
          </div>
        </>
      ) : null}
    </div>
  )
}
