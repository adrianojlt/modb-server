import { useEffect, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { apiClient } from '../../api/client.js'
import InstallStateBadge from '../../components/admin/InstallStateBadge.jsx'
import InstallSummaryCard from '../../components/admin/InstallSummaryCard.jsx'
import Spinner from '../../components/Spinner.jsx'
import {
  formatDateTime,
  formatRelativeTime,
  getInstallPath,
  getOutcomeBadgeClass,
  truncateId,
} from '../../utils/adminFormat.js'
import { getInstallInfoGroups } from '../../utils/installInfo.js'

const LABEL_MAX_LENGTH = 120
const EVENTS_DAYS = 90
const EVENTS_SIZE = 20

function ErrorBanner({ message, onRetry }) {
  return (
    <div
      role="alert"
      className="flex flex-col gap-3 rounded-2xl border border-danger/30 bg-danger/10 p-4 sm:flex-row sm:items-center sm:justify-between"
    >
      <p className="text-sm text-danger">{message}</p>
      <button
        type="button"
        onClick={onRetry}
        className="shrink-0 cursor-pointer rounded-lg border border-danger/40 bg-canvas px-3 py-1.5 text-xs font-semibold text-danger transition-colors hover:bg-danger/15"
      >
        Tentar novamente
      </button>
    </div>
  )
}

function RecentEvents({ installId }) {
  const [refreshTick, setRefreshTick] = useState(0)
  const [events, setEvents] = useState(null)
  const [errorMessage, setErrorMessage] = useState('')

  const filter = `installId=${encodeURIComponent(installId)}&days=${EVENTS_DAYS}`

  useEffect(() => {
    let cancelled = false
    const controller = new AbortController()
    setErrorMessage('')

    apiClient
      .get(`/admin/events?${filter}&size=${EVENTS_SIZE}`, { signal: controller.signal })
      .then((response) => {
        if (!cancelled) {
          setEvents(response?.items ?? [])
        }
      })
      .catch((error) => {
        if (cancelled || error?.name === 'AbortError') {
          return
        }
        setErrorMessage(
          error?.message || 'Não foi possível carregar os eventos desta instalação.',
        )
      })

    return () => {
      cancelled = true
      controller.abort()
    }
  }, [filter, refreshTick])

  return (
    <section className="rounded-2xl border border-border bg-surface p-5">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h2 className="text-base font-semibold text-text">Últimos eventos</h2>
        <Link
          to={`/admin/events?${filter}`}
          className="text-xs font-semibold text-accent hover:underline"
        >
          Ver em Eventos
        </Link>
      </div>

      <div className="mt-4">
        {errorMessage ? (
          <ErrorBanner
            message={errorMessage}
            onRetry={() => setRefreshTick((tick) => tick + 1)}
          />
        ) : !events ? (
          <div className="flex justify-center py-8">
            <Spinner />
          </div>
        ) : events.length === 0 ? (
          <div className="rounded-xl border border-dashed border-border bg-canvas/50 px-4 py-8 text-center text-sm text-text-muted">
            Sem eventos nos últimos {EVENTS_DAYS} dias.
          </div>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full min-w-[560px] border-collapse text-left text-xs">
              <thead>
                <tr className="border-b border-border text-[11px] font-semibold uppercase tracking-wider text-text-subtle">
                  <th className="py-2.5 pr-3">Data / Hora</th>
                  <th className="px-3 py-2.5">Evento</th>
                  <th className="px-3 py-2.5">Estado</th>
                  <th className="px-3 py-2.5">Alvo</th>
                  <th className="py-2.5 pl-3">Versão</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-border/70">
                {events.map((item) => (
                  <tr key={item.id}>
                    <td className="whitespace-nowrap py-2.5 pr-3 tabular-nums text-text-muted">
                      {formatDateTime(item.createdAt, true)}
                    </td>
                    <td className="whitespace-nowrap px-3 py-2.5 font-mono font-medium text-text">
                      {item.eventType}
                    </td>
                    <td className="whitespace-nowrap px-3 py-2.5">
                      <span
                        className={`inline-flex rounded-full border px-2 py-0.5 text-[11px] font-semibold ${getOutcomeBadgeClass(
                          item.outcome,
                        )}`}
                      >
                        {item.outcome}
                      </span>
                    </td>
                    <td className="max-w-[200px] truncate px-3 py-2.5 font-mono text-text">
                      {item.target || '-'}
                    </td>
                    <td className="whitespace-nowrap py-2.5 pl-3 font-mono text-text-muted">
                      {item.appVersion || '-'}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>
    </section>
  )
}

function InstallDetail({ installId }) {
  const [refreshTick, setRefreshTick] = useState(0)
  const [install, setInstall] = useState(null)
  const [notFound, setNotFound] = useState(false)
  const [errorMessage, setErrorMessage] = useState('')

  const [labelInput, setLabelInput] = useState('')
  const [savingAction, setSavingAction] = useState(null)
  const [saveError, setSaveError] = useState('')

  const apiPath = getInstallPath(installId)

  useEffect(() => {
    let cancelled = false
    const controller = new AbortController()
    setErrorMessage('')

    apiClient
      .get(apiPath, { signal: controller.signal })
      .then((response) => {
        if (!cancelled) {
          setInstall(response)
          setLabelInput(response.label ?? '')
        }
      })
      .catch((error) => {
        if (cancelled || error?.name === 'AbortError') {
          return
        }
        if (error?.status === 404) {
          setNotFound(true)
          return
        }
        setErrorMessage(error?.message || 'Não foi possível carregar a instalação.')
      })

    return () => {
      cancelled = true
      controller.abort()
    }
  }, [apiPath, refreshTick])

  // The PUT replaces both values, so each action sends the other one as it is stored.
  const save = async (action, changes) => {
    setSavingAction(action)
    setSaveError('')

    try {
      const saved = await apiClient.put(apiPath, {
        label: install.label,
        confirmed: install.confirmed,
        ...changes,
      })
      setInstall(saved)
      return saved
    } catch (error) {
      setSaveError(error?.message || 'Não foi possível guardar. Tenta novamente.')
      return null
    } finally {
      setSavingAction(null)
    }
  }

  const handleSaveLabel = async (event) => {
    event.preventDefault()
    const saved = await save('label', { label: labelInput.trim() })
    if (saved) {
      // Keeps what was typed while the request was running.
      setLabelInput((current) => (current === labelInput ? (saved.label ?? '') : current))
    }
  }

  if (notFound) {
    return (
      <div className="rounded-2xl border border-border bg-surface px-6 py-14 text-center">
        <p className="text-sm font-medium text-text">Instalação não encontrada.</p>
        <p className="mt-1 break-all font-mono text-xs text-text-muted">{installId}</p>
      </div>
    )
  }

  if (errorMessage) {
    return (
      <ErrorBanner
        message={errorMessage}
        onRetry={() => setRefreshTick((tick) => tick + 1)}
      />
    )
  }

  if (!install) {
    return (
      <div className="flex flex-col items-center justify-center gap-3 rounded-2xl border border-border bg-surface py-16">
        <Spinner className="h-7 w-7 text-accent" />
        <p className="text-sm text-text-muted">A carregar instalação...</p>
      </div>
    )
  }

  const infoGroups = getInstallInfoGroups(install)
  const sameDevice = install.sameDevice ?? []
  const isSaving = savingAction !== null
  const labelChanged = labelInput.trim() !== (install.label ?? '')

  return (
    <>
      {/* Header */}
      <div>
        <div className="flex flex-wrap items-center gap-3">
          <h1 className="min-w-0 break-words text-2xl font-bold tracking-tight text-text">
            {install.displayName || truncateId(install.installId)}
          </h1>
          <InstallStateBadge confirmed={install.confirmed} />
        </div>
        <p className="mt-1 break-all font-mono text-xs text-text-subtle">{install.installId}</p>
        <p className="mt-1 text-sm text-text-muted">
          Última atividade:{' '}
          <span title={formatDateTime(install.lastSeenAt, true)}>
            {formatRelativeTime(install.lastSeenAt)}
          </span>
          . Primeira atividade: {formatDateTime(install.firstSeenAt)}.
        </p>
      </div>

      {/* Name, confirmation and account */}
      <section className="space-y-4 rounded-2xl border border-border bg-surface p-5">
        <form
          onSubmit={handleSaveLabel}
          className="flex flex-col gap-3 sm:flex-row sm:items-end"
        >
          <label className="flex min-w-0 flex-1 flex-col gap-1.5">
            <span className="text-[11px] font-semibold uppercase tracking-wider text-text-subtle">
              Nome
            </span>
            <input
              type="text"
              value={labelInput}
              maxLength={LABEL_MAX_LENGTH}
              onChange={(event) => setLabelInput(event.target.value)}
              placeholder="ex. TV da sala"
              className="rounded-xl border border-border bg-canvas px-3 py-2 text-sm text-text placeholder:text-text-subtle focus:border-accent focus:outline-none"
            />
          </label>

          {install.userName && (
            <div className="min-w-0 flex-1">
              <span className="block text-[11px] font-semibold uppercase tracking-wider text-text-subtle">
                Nome indicado na app
              </span>
              <span className="mt-1.5 block break-words py-2 text-sm text-text">
                {install.userName}
              </span>
            </div>
          )}

          <div className="flex flex-wrap gap-2">
            <button
              type="submit"
              disabled={isSaving || !labelChanged}
              className="cursor-pointer rounded-xl bg-accent px-3.5 py-2 text-xs font-semibold text-on-accent transition-colors hover:bg-accent-hover disabled:cursor-not-allowed disabled:opacity-60"
            >
              {savingAction === 'label' ? 'A guardar...' : 'Guardar'}
            </button>
            <button
              type="button"
              disabled={isSaving}
              onClick={() => save('confirmed', { confirmed: !install.confirmed })}
              className="cursor-pointer rounded-xl border border-border px-3.5 py-2 text-xs font-medium text-text transition-colors hover:border-border-strong hover:bg-surface-elevated disabled:cursor-not-allowed disabled:opacity-60"
            >
              {savingAction === 'confirmed'
                ? 'A guardar...'
                : install.confirmed
                  ? 'Remover confirmação'
                  : 'Confirmar instalação'}
            </button>
          </div>
        </form>

        {saveError && (
          <p
            role="alert"
            className="rounded-xl border border-danger/30 bg-danger/10 px-4 py-3 text-xs text-danger"
          >
            {saveError}
          </p>
        )}

        {install.userEmail && (
          <p className="break-words text-sm text-text-muted">
            Conta ligada: <span className="font-medium text-text">{install.userEmail}</span>
          </p>
        )}
      </section>

      {/* Device info */}
      <div className="grid grid-cols-1 gap-6 lg:grid-cols-2">
        {infoGroups.map((group) => (
          <section
            key={group.title}
            className="min-w-0 rounded-2xl border border-border bg-surface p-5"
          >
            <h2 className="text-base font-semibold text-text">{group.title}</h2>
            <dl className="mt-3 divide-y divide-border/70 text-sm">
              {group.rows.map((row) => (
                <div key={row.key} className="flex justify-between gap-4 py-2">
                  <dt className="min-w-0 break-words text-text-muted">{row.label}</dt>
                  <dd className="min-w-0 break-words text-right text-text">{row.value}</dd>
                </div>
              ))}
            </dl>
          </section>
        ))}
      </div>

      {/* Other installs of the same device */}
      {sameDevice.length > 0 && (
        <section className="rounded-2xl border border-border bg-surface p-5">
          <h2 className="text-base font-semibold text-text">
            Outras instalações deste aparelho
          </h2>
          <div className="mt-4 space-y-2">
            {sameDevice.map((other) => (
              <InstallSummaryCard key={other.installId} install={other} />
            ))}
          </div>
        </section>
      )}

      <RecentEvents installId={installId} />
    </>
  )
}

export default function AdminInstallDetailPage() {
  const { installId } = useParams()

  return (
    <div className="space-y-6">
      <Link
        to="/admin/installs"
        className="inline-block text-xs font-medium text-text-muted hover:text-text"
      >
        Voltar às instalações
      </Link>

      {/* The key gives each install its own state: nothing typed or loaded passes to the next one. */}
      <InstallDetail key={installId} installId={installId} />
    </div>
  )
}
