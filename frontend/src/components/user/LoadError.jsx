/** Error of a page that did not load. Without `onRetry` there is no use in trying again. */
export default function LoadError({ message, onRetry }) {
  return (
    <div
      role="alert"
      className="flex flex-col gap-3 rounded-2xl border border-danger/30 bg-danger/10 p-4 sm:flex-row sm:items-center sm:justify-between"
    >
      <p className="text-sm text-danger">{message}</p>
      {onRetry && (
        <button
          type="button"
          onClick={onRetry}
          className="shrink-0 cursor-pointer rounded-lg border border-danger/40 bg-canvas px-3 py-1.5 text-xs font-semibold text-danger transition-colors hover:bg-danger/15"
        >
          Tentar novamente
        </button>
      )}
    </div>
  )
}
