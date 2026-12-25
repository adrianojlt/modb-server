export default function InstallStateBadge({ confirmed }) {
  return (
    <span
      className={`inline-flex shrink-0 whitespace-nowrap rounded-full border px-2 py-0.5 text-[11px] font-semibold ${
        confirmed
          ? 'border-success/30 bg-success/15 text-success'
          : 'border-warning/30 bg-warning/15 text-warning'
      }`}
    >
      {confirmed ? 'Confirmada' : 'Por confirmar'}
    </span>
  )
}
