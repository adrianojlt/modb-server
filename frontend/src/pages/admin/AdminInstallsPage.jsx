import { useEffect, useState } from 'react'
import { useNavigate, useSearchParams } from 'react-router-dom'
import { apiClient } from '../../api/client.js'
import InstallLink from '../../components/admin/InstallLink.jsx'
import InstallStateBadge from '../../components/admin/InstallStateBadge.jsx'
import Spinner from '../../components/Spinner.jsx'
import {
  formatDateTime,
  formatDeviceType,
  formatNumber,
  formatRelativeTime,
  getInstallPath,
} from '../../utils/adminFormat.js'

const PAGE_SIZE = 50

const STATUS_OPTIONS = [
  { value: 'all', label: 'Todas' },
  { value: 'unconfirmed', label: 'Por confirmar' },
  { value: 'confirmed', label: 'Confirmadas' },
]

function parsePage(rawPage) {
  const parsed = Number.parseInt(rawPage ?? '', 10)
  return Number.isFinite(parsed) && parsed >= 0 ? parsed : 0
}

function parseStatus(rawStatus) {
  return STATUS_OPTIONS.some((option) => option.value === rawStatus) ? rawStatus : 'all'
}

export default function AdminInstallsPage() {
  const navigate = useNavigate()
  const [searchParams, setSearchParams] = useSearchParams()
  const status = parseStatus(searchParams.get('status'))
  const page = parsePage(searchParams.get('page'))

  const [refreshTick, setRefreshTick] = useState(0)
  const [data, setData] = useState(null)
  const [loading, setLoading] = useState(true)
  const [errorMessage, setErrorMessage] = useState('')

  useEffect(() => {
    let cancelled = false
    const controller = new AbortController()
    setLoading(true)
    setErrorMessage('')

    apiClient
      .get(`/admin/installs?status=${status}&page=${page}&size=${PAGE_SIZE}`, {
        signal: controller.signal,
      })
      .then((response) => {
        if (!cancelled) {
          setData(response)
        }
      })
      .catch((error) => {
        if (cancelled || error?.name === 'AbortError') {
          return
        }
        setErrorMessage(
          error?.message || 'Não foi possível carregar a lista de instalações.',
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
  }, [status, page, refreshTick])

  const selectStatus = (nextStatus) => {
    const next = new URLSearchParams(searchParams)
    if (nextStatus === 'all') {
      next.delete('status')
    } else {
      next.set('status', nextStatus)
    }
    next.delete('page')
    setSearchParams(next)
  }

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

  const items = data?.items ?? []
  const currentPage = data?.page ?? page
  const totalPages = data?.totalPages ?? 0
  const totalElements = data?.totalElements ?? 0
  const rangeStart = totalElements === 0 ? 0 : currentPage * PAGE_SIZE + 1
  const rangeEnd = Math.min(totalElements, (currentPage + 1) * PAGE_SIZE)

  return (
    <div className="space-y-6">
      {/* Header */}
      <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-text">Instalações</h1>
          <p className="mt-1 text-sm text-text-muted">
            Aparelhos com a app instalada. Clica numa linha para ver o detalhe, dar um nome e confirmar.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <div
            className="inline-flex rounded-xl border border-border bg-surface p-1"
            role="group"
            aria-label="Filtrar por estado"
          >
            {STATUS_OPTIONS.map((option) => {
              const active = option.value === status
              return (
                <button
                  key={option.value}
                  type="button"
                  aria-pressed={active}
                  onClick={() => selectStatus(option.value)}
                  className={`cursor-pointer rounded-lg px-3 py-1.5 text-xs font-semibold transition-colors ${
                    active ? 'bg-accent text-on-accent' : 'text-text-muted hover:text-text'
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

      {/* Installs table */}
      <section className="overflow-hidden rounded-2xl border border-border bg-surface">
        {loading && !data ? (
          <div className="flex flex-col items-center justify-center gap-3 py-16">
            <Spinner className="h-7 w-7 text-accent" />
            <p className="text-sm text-text-muted">A carregar instalações...</p>
          </div>
        ) : items.length === 0 ? (
          <div className="px-6 py-14 text-center">
            <p className="text-sm font-medium text-text">Nenhuma instalação encontrada.</p>
          </div>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full min-w-[760px] border-collapse text-left text-xs">
              <thead>
                <tr className="border-b border-border bg-canvas/50 text-[11px] font-semibold uppercase tracking-wider text-text-subtle">
                  <th className="px-4 py-3">Nome</th>
                  <th className="px-3 py-3">Aparelho</th>
                  <th className="px-3 py-3">Tipo</th>
                  <th className="px-3 py-3">Versão</th>
                  <th className="px-3 py-3">Última atividade</th>
                  <th className="px-4 py-3">Estado</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-border/70">
                {items.map((install) => {
                  const device = [install.manufacturer, install.model].filter(Boolean).join(' ')

                  return (
                    <tr
                      key={install.installId}
                      onClick={() => navigate(getInstallPath(install.installId))}
                      className="cursor-pointer transition-colors hover:bg-surface-elevated"
                    >
                      <td className="px-4 py-3">
                        <InstallLink
                          installId={install.installId}
                          name={install.displayName}
                          className="inline-block max-w-[240px] truncate align-middle text-sm"
                        />
                      </td>
                      <td
                        title={device || undefined}
                        className="max-w-[200px] truncate px-3 py-3 text-text-muted"
                      >
                        {device || '-'}
                      </td>
                      <td className="whitespace-nowrap px-3 py-3 text-text-muted">
                        {formatDeviceType(install.deviceType)}
                      </td>
                      <td className="whitespace-nowrap px-3 py-3 font-mono text-text-muted">
                        {install.appVersion || '-'}
                      </td>
                      <td
                        title={formatDateTime(install.lastSeenAt, true)}
                        className="whitespace-nowrap px-3 py-3 text-text-muted"
                      >
                        {formatRelativeTime(install.lastSeenAt)}
                      </td>
                      <td className="whitespace-nowrap px-4 py-3">
                        <InstallStateBadge confirmed={install.confirmed} />
                      </td>
                    </tr>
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
              <strong className="text-text">{formatNumber(totalElements)}</strong> instalações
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
