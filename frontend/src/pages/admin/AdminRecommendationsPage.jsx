import { useEffect, useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { apiClient } from '../../api/client.js'
import Spinner from '../../components/Spinner.jsx'
import { formatDateTime, formatNumber, formatRelativeTime } from '../../utils/adminFormat.js'
import { formatTitleDetails } from '../../utils/titles.js'

const PAGE_SIZE = 50

const STATUS_LABELS = {
  NOT_STARTED: 'Não começou',
  STARTED: 'A ver',
  WATCHED: 'Visto',
}

/** What the user had already done with the title when it was recommended. */
const PREVIOUS_STATUS_LABELS = {
  STARTED: 'Já tinha começado antes',
  WATCHED: 'Já tinha visto antes',
}

function parsePage(rawPage) {
  const parsed = Number.parseInt(rawPage ?? '', 10)
  return Number.isFinite(parsed) && parsed >= 0 ? parsed : 0
}

/** For example "A ver · T1 E3 · 40% · 2 episódios vistos". Only a series that was started has episodes. */
function getStatusText({ status, progressPercent, lastSeason, lastEpisode, watchedEpisodes }) {
  const parts = [STATUS_LABELS[status]]

  if (lastEpisode !== null) {
    parts.push(`T${lastSeason} E${lastEpisode}`)
  }
  if (progressPercent !== null) {
    parts.push(`${progressPercent}%`)
  }
  if (lastEpisode !== null) {
    parts.push(watchedEpisodes === 1 ? '1 episódio visto' : `${watchedEpisodes} episódios vistos`)
  }

  return parts.join(' · ')
}

export default function AdminRecommendationsPage() {
  const [searchParams, setSearchParams] = useSearchParams()
  const page = parsePage(searchParams.get('page'))

  const [refreshTick, setRefreshTick] = useState(0)
  const [data, setData] = useState(null)
  const [loading, setLoading] = useState(true)
  const [errorMessage, setErrorMessage] = useState('')

  const [confirmId, setConfirmId] = useState(null)
  const [removingId, setRemovingId] = useState(null)
  const [actionError, setActionError] = useState('')

  useEffect(() => {
    const controller = new AbortController()
    const { signal } = controller
    setLoading(true)
    setErrorMessage('')

    apiClient
      .get(`/admin/recommendations?page=${page}&size=${PAGE_SIZE}`, { signal })
      .then((response) => {
        if (!signal.aborted) {
          setData(response)
        }
      })
      .catch(() => {
        if (!signal.aborted) {
          setErrorMessage('Não foi possível carregar as recomendações.')
        }
      })
      .finally(() => {
        if (!signal.aborted) {
          setLoading(false)
        }
      })

    return () => controller.abort()
  }, [page, refreshTick])

  const items = data?.items ?? []
  const currentPage = data?.page ?? page
  const totalPages = data?.totalPages ?? 0
  const totalElements = data?.totalElements ?? 0
  const rangeStart = totalElements === 0 ? 0 : currentPage * PAGE_SIZE + 1
  const rangeEnd = Math.min(totalElements, (currentPage + 1) * PAGE_SIZE)
  const pagingDisabled = loading || removingId !== null

  const goToPage = (nextPage, options) => {
    const clamped = Math.max(0, nextPage)
    const next = new URLSearchParams(searchParams)
    if (clamped === 0) {
      next.delete('page')
    } else {
      next.set('page', String(clamped))
    }
    setSearchParams(next, options)
  }

  const handleConfirmRemove = async (recommendationId) => {
    setRemovingId(recommendationId)
    setActionError('')

    try {
      await apiClient.delete(`/admin/recommendations/${recommendationId}`)
    } catch (error) {
      // With a 404 it was already removed, for example in another tab.
      if (error?.status !== 404) {
        setActionError('Não foi possível remover a recomendação. Tenta novamente.')
        setRemovingId(null)
        return
      }
    }

    setRemovingId(null)
    setConfirmId(null)
    setData((prev) => ({
      ...prev,
      items: prev.items.filter((item) => item.recommendationId !== recommendationId),
      totalElements: prev.totalElements - 1,
    }))
    if (items.length === 1 && page > 0) {
      goToPage(page - 1, { replace: true })
    } else {
      // The first one of the next page takes the free place.
      setRefreshTick((tick) => tick + 1)
    }
  }

  return (
    <div className="space-y-6">
      {/* Header */}
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-text">Recomendações</h1>
          <p className="mt-1 text-sm text-text-muted">
            Títulos recomendados a cada utilizador, e em que ponto vão na aplicação.
          </p>
        </div>

        <button
          type="button"
          onClick={() => setRefreshTick((tick) => tick + 1)}
          disabled={loading}
          className="inline-flex cursor-pointer items-center gap-2 self-start rounded-xl border border-border bg-surface px-3.5 py-2 text-xs font-medium text-text transition-colors hover:border-border-strong hover:bg-surface-elevated disabled:cursor-not-allowed disabled:opacity-60 sm:self-auto"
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

      {/* Load error banner */}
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

      {/* Error banner of the actions on a row */}
      {actionError && (
        <div
          role="alert"
          className="flex items-center justify-between gap-3 rounded-2xl border border-danger/30 bg-danger/10 px-4 py-3"
        >
          <p className="text-xs text-danger">{actionError}</p>
          <button
            type="button"
            onClick={() => setActionError('')}
            className="cursor-pointer text-xs font-semibold text-danger hover:underline"
          >
            Fechar
          </button>
        </div>
      )}

      {/* Recommendations table. Without data, the error says it all. */}
      {(data || loading) && (
        <section className="overflow-hidden rounded-2xl border border-border bg-surface">
          {loading && items.length === 0 ? (
            <div className="flex flex-col items-center justify-center gap-3 py-16">
              <Spinner className="h-7 w-7 text-accent" />
              <p className="text-sm text-text-muted">A carregar recomendações...</p>
            </div>
          ) : items.length === 0 ? (
            <div className="px-6 py-14 text-center">
              <p className="text-sm font-medium text-text">Nenhuma recomendação encontrada.</p>
            </div>
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full min-w-[860px] border-collapse text-left text-xs">
                <thead>
                  <tr className="border-b border-border bg-canvas/50 text-[11px] font-semibold uppercase tracking-wider text-text-subtle">
                    <th className="px-4 py-3">Título</th>
                    <th className="px-3 py-3">Utilizador</th>
                    <th className="px-3 py-3">Data</th>
                    <th className="px-3 py-3">Estado</th>
                    <th className="px-4 py-3">Ações</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-border/70 align-top">
                  {items.map((item) => {
                    const previousLabel = PREVIOUS_STATUS_LABELS[item.previousStatus]
                    const isConfirming = confirmId === item.recommendationId
                    const isRemoving = removingId === item.recommendationId

                    return (
                      <tr
                        key={item.recommendationId}
                        className="transition-colors hover:bg-surface-elevated/40"
                      >
                        <td className="px-4 py-4">
                          <div className="min-w-[200px] max-w-sm break-words">
                            <p className="text-sm font-semibold text-text">{item.title}</p>
                            <p className="mt-0.5 text-xs text-text-muted">
                              {formatTitleDetails(item)}
                            </p>
                            {item.message && (
                              <p className="mt-2 border-l-2 border-border-strong pl-2 text-xs text-text-muted">
                                {item.message}
                              </p>
                            )}
                          </div>
                        </td>

                        <td className="px-3 py-4">
                          <p className="font-medium text-text">
                            {item.userDisplayName || 'Sem nome'}
                          </p>
                          <p className="mt-0.5 text-text-muted">{item.userEmail}</p>
                        </td>

                        <td className="whitespace-nowrap px-3 py-4">
                          <span
                            title={formatDateTime(item.recommendedAt, true)}
                            className="block font-medium text-text"
                          >
                            {formatRelativeTime(item.recommendedAt)}
                          </span>
                          <span className="mt-0.5 block text-[11px] text-text-subtle">
                            {formatDateTime(item.recommendedAt)}
                          </span>
                        </td>

                        <td className="px-3 py-4">
                          <p className="whitespace-nowrap font-medium text-text">
                            {getStatusText(item)}
                          </p>
                          {(item.dismissedAt || previousLabel) && (
                            <div className="mt-2 flex flex-wrap gap-1.5">
                              {item.dismissedAt && (
                                <span
                                  title={formatDateTime(item.dismissedAt, true)}
                                  className="inline-flex whitespace-nowrap rounded-full border border-warning/30 bg-warning/15 px-2 py-0.5 text-[11px] font-semibold text-warning"
                                >
                                  Dispensada
                                </span>
                              )}
                              {previousLabel && (
                                <span className="inline-flex whitespace-nowrap rounded-full border border-border-strong bg-canvas px-2 py-0.5 text-[11px] font-semibold text-text-muted">
                                  {previousLabel}
                                </span>
                              )}
                            </div>
                          )}
                        </td>

                        <td className="whitespace-nowrap px-4 py-4">
                          {isConfirming ? (
                            <div className="flex items-center gap-1.5">
                              <button
                                type="button"
                                disabled={isRemoving}
                                onClick={() => handleConfirmRemove(item.recommendationId)}
                                className="cursor-pointer rounded-lg bg-danger px-2.5 py-1 text-[11px] font-semibold text-canvas transition-opacity hover:opacity-90 disabled:cursor-not-allowed disabled:opacity-60"
                              >
                                {isRemoving ? 'A remover...' : 'Confirmar'}
                              </button>
                              <button
                                type="button"
                                disabled={isRemoving}
                                onClick={() => setConfirmId(null)}
                                className="cursor-pointer rounded-lg border border-border px-2.5 py-1 text-[11px] font-medium text-text-muted transition-colors hover:border-border-strong hover:text-text disabled:cursor-not-allowed disabled:opacity-60"
                              >
                                Cancelar
                              </button>
                            </div>
                          ) : (
                            <button
                              type="button"
                              disabled={removingId !== null}
                              onClick={() => {
                                setActionError('')
                                setConfirmId(item.recommendationId)
                              }}
                              className="cursor-pointer rounded-lg border border-danger/30 bg-danger/10 px-2.5 py-1 text-[11px] font-semibold text-danger transition-colors hover:bg-danger/20 disabled:cursor-not-allowed disabled:opacity-60"
                            >
                              Remover
                            </button>
                          )}
                        </td>
                      </tr>
                    )
                  })}
                </tbody>
              </table>
            </div>
          )}

          {/* Pagination footer */}
          {totalElements > 0 && (
            <div className="flex flex-col gap-3 border-t border-border bg-canvas/40 px-4 py-3 text-xs text-text-muted sm:flex-row sm:items-center sm:justify-between">
              <span>
                A mostrar <strong className="text-text">{formatNumber(rangeStart)}</strong> -{' '}
                <strong className="text-text">{formatNumber(rangeEnd)}</strong> de{' '}
                <strong className="text-text">{formatNumber(totalElements)}</strong> recomendações
              </span>

              <div className="flex items-center gap-2">
                <button
                  type="button"
                  disabled={currentPage <= 0 || pagingDisabled}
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
                  disabled={currentPage + 1 >= totalPages || pagingDisabled}
                  onClick={() => goToPage(currentPage + 1)}
                  className="cursor-pointer rounded-lg border border-border bg-surface px-3 py-1.5 font-medium text-text transition-colors hover:border-border-strong disabled:cursor-not-allowed disabled:opacity-40"
                >
                  Seguinte
                </button>
              </div>
            </div>
          )}
        </section>
      )}
    </div>
  )
}
