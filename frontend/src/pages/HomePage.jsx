import { Link } from 'react-router-dom'
import { useAuth } from '../context/AuthContext.jsx'

export default function HomePage() {
  const { user } = useAuth()

  return (
    <div className="mx-auto max-w-md space-y-6">
      <div>
        <h1 className="text-2xl font-bold tracking-tight text-text">A tua conta MoDb</h1>
        <p className="mt-1 text-sm text-text-muted">
          Sincronização ativa entre os teus dispositivos.
        </p>
      </div>

      <div className="rounded-2xl border border-border bg-surface p-4">
        <div className="flex items-start justify-between gap-3">
          <div className="min-w-0">
            <p className="truncate text-base font-semibold text-text">
              {user?.displayName || 'Utilizador MoDb'}
            </p>
            <p className="truncate text-sm text-text-muted">{user?.email}</p>
          </div>
          <span className="shrink-0 rounded-full border border-success/30 bg-success/10 px-2.5 py-0.5 text-xs font-medium text-success">
            Conta ativa
          </span>
        </div>
      </div>

      <div className="space-y-3">
        <Link
          to="/link"
          className="flex w-full items-center justify-center gap-2 rounded-xl bg-accent px-4 py-3 text-sm font-semibold text-on-accent transition-colors hover:bg-accent-hover active:bg-accent-active"
        >
          <svg className="h-5 w-5" viewBox="0 0 24 24" fill="none" aria-hidden="true">
            <rect
              x="3"
              y="4"
              width="18"
              height="13"
              rx="2"
              stroke="currentColor"
              strokeWidth="2"
            />
            <path
              d="M8 21h8M12 17v4"
              stroke="currentColor"
              strokeWidth="2"
              strokeLinecap="round"
            />
          </svg>
          <span>Ligar TV</span>
        </Link>
        <p className="text-center text-xs text-text-muted">
          Introduz o código apresentado na tua Android TV ou Box para iniciar sessão.
        </p>
      </div>
    </div>
  )
}
