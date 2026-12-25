import { formatDateTime, formatDeviceType, formatRelativeTime } from '../../utils/adminFormat.js'
import InstallLink from './InstallLink.jsx'
import InstallStateBadge from './InstallStateBadge.jsx'

export default function InstallSummaryCard({ install }) {
  return (
    <div className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-border bg-canvas px-3 py-2 text-xs">
      <div className="min-w-0">
        <div className="flex items-center gap-2">
          <span className="shrink-0 rounded bg-surface-elevated px-1.5 py-0.5 text-[10px] font-semibold uppercase tracking-wider text-text-muted">
            {formatDeviceType(install.deviceType)}
          </span>
          <InstallLink
            installId={install.installId}
            name={install.displayName}
            className="max-w-[200px] truncate"
          />
        </div>
        <p
          title={formatDateTime(install.lastSeenAt, true)}
          className="mt-0.5 text-[11px] text-text-subtle"
        >
          Última atividade: {formatRelativeTime(install.lastSeenAt)}
        </p>
      </div>
      <InstallStateBadge confirmed={install.confirmed} />
    </div>
  )
}
