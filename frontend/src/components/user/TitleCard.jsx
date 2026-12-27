import { useState } from 'react'
import { formatTitleDetails, getSafePosterUrl } from '../../utils/titles.js'

function TitlePoster({ poster }) {
  const [failedUrl, setFailedUrl] = useState(null)
  const url = getSafePosterUrl(poster)

  if (!url || url === failedUrl) {
    return (
      <div className="flex h-30 w-20 shrink-0 items-center justify-center rounded-lg border border-border bg-canvas text-text-subtle">
        <svg className="h-7 w-7" viewBox="0 0 24 24" fill="none" aria-hidden="true">
          <rect x="3" y="4" width="18" height="16" rx="2" stroke="currentColor" strokeWidth="2" />
          <path d="M8 4v16M16 4v16M3 12h18" stroke="currentColor" strokeWidth="2" />
        </svg>
      </div>
    )
  }

  return (
    <img
      src={url}
      alt=""
      loading="lazy"
      referrerPolicy="no-referrer"
      onError={() => setFailedUrl(url)}
      className="h-30 w-20 shrink-0 rounded-lg border border-border bg-canvas object-cover"
    />
  )
}

/** One title of a list. `children` is its action button. */
export default function TitleCard({ item, errorMessage, children }) {
  const details = formatTitleDetails(item)

  return (
    <li className="flex gap-4 rounded-2xl border border-border bg-surface p-3">
      <TitlePoster poster={item.poster} />
      <div className="flex min-w-0 flex-1 flex-col items-start">
        <h2 className="max-w-full break-words text-sm font-semibold text-text">{item.title}</h2>
        {details && <p className="mt-1 max-w-full break-words text-xs text-text-muted">{details}</p>}
        <div className="mt-auto pt-3">{children}</div>
        {errorMessage && (
          <p role="alert" className="mt-2 text-xs text-danger">
            {errorMessage}
          </p>
        )}
      </div>
    </li>
  )
}
