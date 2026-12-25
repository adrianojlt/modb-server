export default function Spinner({
  label = 'A carregar...',
  className = 'h-6 w-6 text-accent',
}) {
  return (
    <span role="status" aria-label={label} className="inline-flex items-center justify-center">
      <svg
        className={`animate-spin ${className}`}
        viewBox="0 0 24 24"
        fill="none"
        aria-hidden="true"
      >
        <circle
          className="opacity-20"
          cx="12"
          cy="12"
          r="10"
          stroke="currentColor"
          strokeWidth="3"
        />
        <path
          className="opacity-95"
          fill="currentColor"
          d="M4 12a8 8 0 0 1 8-8v3a5 5 0 0 0-5 5H4Z"
        />
      </svg>
    </span>
  )
}
