import { useEffect, useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import { apiClient } from '../../api/client.js'
import InstallSummaryCard from '../../components/admin/InstallSummaryCard.jsx'
import Spinner from '../../components/Spinner.jsx'
import {
  formatDateTime,
  formatDeviceType,
  formatNumber,
  formatRelativeTime,
} from '../../utils/adminFormat.js'

const PAGE_SIZE = 50

const ROLE_BADGE_STYLES = {
  ADMIN: 'border-accent/30 bg-accent/15 text-accent',
  // Dashed and without fill, because the warning and the accent colors are both yellow.
  PENDING: 'border-dashed border-warning bg-transparent text-warning',
  USER: 'border-border-strong bg-canvas text-text-muted',
}

function parsePage(rawPage) {
  const parsed = Number.parseInt(rawPage ?? '', 10)
  return Number.isFinite(parsed) && parsed >= 0 ? parsed : 0
}

export default function AdminUsersPage() {
  const [searchParams, setSearchParams] = useSearchParams()
  const page = parsePage(searchParams.get('page'))

  const [refreshTick, setRefreshTick] = useState(0)
  const [data, setData] = useState(null)
  const [loading, setLoading] = useState(true)
  const [errorMessage, setErrorMessage] = useState('')

  const [confirmSessionId, setConfirmSessionId] = useState(null)
  const [revokingSessionId, setRevokingSessionId] = useState(null)
  const [confirmApprovalUserId, setConfirmApprovalUserId] = useState(null)
  const [approvingUserId, setApprovingUserId] = useState(null)
  const [actionError, setActionError] = useState('')

  useEffect(() => {
    let cancelled = false
    const controller = new AbortController()
    setLoading(true)
    setErrorMessage('')

    apiClient
      .get(`/admin/users?page=${page}&size=${PAGE_SIZE}`, { signal: controller.signal })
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
          error?.message || 'Não foi possível carregar a lista de utilizadores.',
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
  }, [page, refreshTick])

  const removeSessionLocally = (userId, sessionId) => {
    setData((prev) => {
      if (!prev) {
        return prev
      }
      return {
        ...prev,
        items: prev.items.map((user) =>
          user.id === userId
            ? {
                ...user,
                sessions: (user.sessions || []).filter((session) => session.id !== sessionId),
              }
            : user,
        ),
      }
    })
  }

  const handleConfirmRevoke = async (userId, sessionId) => {
    setRevokingSessionId(sessionId)
    setActionError('')

    try {
      await apiClient.delete(`/admin/sessions/${sessionId}`)
      removeSessionLocally(userId, sessionId)
      setConfirmSessionId(null)
    } catch (error) {
      if (error?.status === 404) {
        removeSessionLocally(userId, sessionId)
        setConfirmSessionId(null)
      } else {
        setActionError(
          error?.message || 'Não foi possível revogar a sessão. Tenta novamente.',
        )
      }
    } finally {
      setRevokingSessionId(null)
    }
  }

  const handleConfirmApproval = async (userId) => {
    setApprovingUserId(userId)
    setActionError('')

    try {
      await apiClient.post(`/admin/users/${userId}/approve`)
      setData((prev) => ({
        ...prev,
        items: prev.items.map((user) =>
          user.id === userId ? { ...user, role: 'USER' } : user,
        ),
      }))
      setConfirmApprovalUserId(null)
    } catch (error) {
      setActionError(error?.message || 'Não foi possível aprovar a conta. Tenta novamente.')
    } finally {
      setApprovingUserId(null)
    }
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
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-text">Utilizadores</h1>
          <p className="mt-1 text-sm text-text-muted">
            Contas registadas, estado de sincronização e gestão de sessões ativas.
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

      {/* Users table */}
      <section className="overflow-hidden rounded-2xl border border-border bg-surface">
        {loading && !data ? (
          <div className="flex flex-col items-center justify-center gap-3 py-16">
            <Spinner className="h-7 w-7 text-accent" />
            <p className="text-sm text-text-muted">A carregar utilizadores...</p>
          </div>
        ) : items.length === 0 ? (
          <div className="px-6 py-14 text-center">
            <p className="text-sm font-medium text-text">Nenhum utilizador encontrado.</p>
          </div>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full min-w-[1180px] border-collapse text-left text-xs">
              <thead>
                <tr className="border-b border-border bg-canvas/50 text-[11px] font-semibold uppercase tracking-wider text-text-subtle">
                  <th className="px-4 py-3">Utilizador</th>
                  <th className="px-3 py-3">Perfil</th>
                  <th className="px-3 py-3">Último acesso</th>
                  <th className="px-3 py-3">Sync</th>
                  <th className="px-4 py-3">Sessões ativas</th>
                  <th className="px-4 py-3">Instalações</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-border/70 align-top">
                {items.map((user) => {
                  const sessions = user.sessions ?? []
                  const installs = user.installs ?? []
                  const isPending = user.role === 'PENDING'
                  const isConfirmingApproval = confirmApprovalUserId === user.id
                  const isApproving = approvingUserId === user.id

                  return (
                    <tr key={user.id} className="transition-colors hover:bg-surface-elevated/40">
                      <td className="px-4 py-4">
                        <div className="min-w-[180px]">
                          <p className="text-sm font-semibold text-text">
                            {user.displayName || 'Sem nome'}
                          </p>
                          <p className="mt-0.5 text-xs text-text-muted">{user.email}</p>
                          <p className="mt-1 font-mono text-[11px] text-text-subtle">
                            #{user.id} · criado {formatDateTime(user.createdAt)}
                          </p>
                        </div>
                      </td>

                      <td className="whitespace-nowrap px-3 py-4">
                        <span
                          className={`inline-flex rounded-full border px-2.5 py-0.5 text-[11px] font-semibold ${
                            ROLE_BADGE_STYLES[user.role]
                          }`}
                        >
                          {isPending ? 'Pendente' : user.role}
                        </span>
                        {isPending && (
                          <div className="mt-2 flex items-center gap-1.5">
                            {isConfirmingApproval ? (
                              <>
                                <button
                                  type="button"
                                  disabled={isApproving}
                                  onClick={() => handleConfirmApproval(user.id)}
                                  className="cursor-pointer rounded-lg bg-accent px-2.5 py-1 text-[11px] font-semibold text-on-accent transition-colors hover:bg-accent-hover disabled:cursor-not-allowed disabled:opacity-60"
                                >
                                  {isApproving ? 'A aprovar...' : 'Confirmar'}
                                </button>
                                <button
                                  type="button"
                                  disabled={isApproving}
                                  onClick={() => setConfirmApprovalUserId(null)}
                                  className="cursor-pointer rounded-lg border border-border px-2.5 py-1 text-[11px] font-medium text-text-muted transition-colors hover:border-border-strong hover:text-text disabled:cursor-not-allowed disabled:opacity-60"
                                >
                                  Cancelar
                                </button>
                              </>
                            ) : (
                              <button
                                type="button"
                                onClick={() => {
                                  setActionError('')
                                  setConfirmApprovalUserId(user.id)
                                }}
                                className="cursor-pointer rounded-lg border border-accent/30 bg-accent/10 px-2.5 py-1 text-[11px] font-semibold text-accent transition-colors hover:bg-accent/20"
                              >
                                Aprovar
                              </button>
                            )}
                          </div>
                        )}
                      </td>

                      <td className="whitespace-nowrap px-3 py-4">
                        <span
                          title={formatDateTime(user.lastSeenAt, true)}
                          className="block font-medium text-text"
                        >
                          {formatRelativeTime(user.lastSeenAt)}
                        </span>
                        {user.lastSeenAt && (
                          <span className="mt-0.5 block text-[11px] text-text-subtle">
                            {formatDateTime(user.lastSeenAt)}
                          </span>
                        )}
                      </td>

                      <td className="whitespace-nowrap px-3 py-4">
                        <span
                          title={formatDateTime(user.lastSyncAt, true)}
                          className="block font-medium text-text"
                        >
                          {formatRelativeTime(user.lastSyncAt)}
                        </span>
                        <span className="mt-0.5 block text-[11px] text-text-subtle">
                          {formatNumber(user.syncedSectionsCount)}{' '}
                          {user.syncedSectionsCount === 1
                            ? 'secção sincronizada'
                            : 'secções sincronizadas'}
                        </span>
                      </td>

                      <td className="px-4 py-4">
                        {sessions.length === 0 ? (
                          <span className="text-xs text-text-subtle">Sem sessões ativas</span>
                        ) : (
                          <div className="space-y-2">
                            {sessions.map((session) => {
                              const isConfirming = confirmSessionId === session.id
                              const isRevoking = revokingSessionId === session.id

                              return (
                                <div
                                  key={session.id}
                                  className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-border bg-canvas px-3 py-2"
                                >
                                  <div className="min-w-0">
                                    <div className="flex items-center gap-2">
                                      <span className="rounded bg-surface-elevated px-1.5 py-0.5 text-[10px] font-semibold uppercase tracking-wider text-text-muted">
                                        {formatDeviceType(session.deviceType)}
                                      </span>
                                      <span className="truncate font-medium text-text">
                                        {session.deviceName || 'Dispositivo'}
                                      </span>
                                    </div>
                                    <p
                                      title={`Último uso: ${formatDateTime(session.lastUsedAt, true)} | Expira: ${formatDateTime(session.expiresAt, true)}`}
                                      className="mt-0.5 text-[11px] text-text-subtle"
                                    >
                                      Último uso: {formatRelativeTime(session.lastUsedAt)}
                                    </p>
                                  </div>

                                  {isConfirming ? (
                                    <div className="flex items-center gap-1.5">
                                      <button
                                        type="button"
                                        disabled={isRevoking}
                                        onClick={() =>
                                          handleConfirmRevoke(user.id, session.id)
                                        }
                                        className="cursor-pointer rounded-lg bg-danger px-2.5 py-1 text-[11px] font-semibold text-canvas transition-opacity hover:opacity-90 disabled:cursor-not-allowed disabled:opacity-60"
                                      >
                                        {isRevoking ? 'A revogar...' : 'Confirmar'}
                                      </button>
                                      <button
                                        type="button"
                                        disabled={isRevoking}
                                        onClick={() => setConfirmSessionId(null)}
                                        className="cursor-pointer rounded-lg border border-border px-2.5 py-1 text-[11px] font-medium text-text-muted transition-colors hover:border-border-strong hover:text-text disabled:cursor-not-allowed disabled:opacity-60"
                                      >
                                        Cancelar
                                      </button>
                                    </div>
                                  ) : (
                                    <button
                                      type="button"
                                      onClick={() => {
                                        setActionError('')
                                        setConfirmSessionId(session.id)
                                      }}
                                      className="shrink-0 cursor-pointer rounded-lg border border-danger/30 bg-danger/10 px-2.5 py-1 text-[11px] font-semibold text-danger transition-colors hover:bg-danger/20"
                                    >
                                      Revogar sessão
                                    </button>
                                  )}
                                </div>
                              )
                            })}
                          </div>
                        )}
                      </td>

                      <td className="px-4 py-4">
                        {installs.length === 0 ? (
                          <span className="text-xs text-text-subtle">Sem instalações</span>
                        ) : (
                          <div className="space-y-2">
                            {installs.map((install) => (
                              <InstallSummaryCard key={install.installId} install={install} />
                            ))}
                          </div>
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
        {data && totalElements > 0 && (
          <div className="flex flex-col gap-3 border-t border-border bg-canvas/40 px-4 py-3 text-xs text-text-muted sm:flex-row sm:items-center sm:justify-between">
            <span>
              A mostrar <strong className="text-text">{formatNumber(rangeStart)}</strong> -{' '}
              <strong className="text-text">{formatNumber(rangeEnd)}</strong> de{' '}
              <strong className="text-text">{formatNumber(totalElements)}</strong> utilizadores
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
