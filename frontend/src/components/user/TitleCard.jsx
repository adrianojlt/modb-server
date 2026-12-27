import { useState } from 'react'
import { formatTitleDetails, formatTitleName, getSafePosterUrl } from '../../utils/titles.js'

const ACTION_CLASSES =
  'inline-flex h-10 cursor-pointer items-center justify-center rounded-lg border border-border bg-surface text-xs font-medium text-text transition-colors hover:border-border-strong aria-disabled:cursor-not-allowed aria-disabled:opacity-60'

function TitlePoster({ title, poster }) {
  const [failedUrl, setFailedUrl] = useState(null)
  const url = getSafePosterUrl(poster)

  if (!url || url === failedUrl) {
    return (
      <div
        aria-hidden="true"
        className="flex aspect-[2/3] w-full items-center justify-center overflow-hidden rounded-lg border border-border bg-surface p-2 text-center text-sm text-text-muted"
      >
        <span className="line-clamp-6 max-w-full break-words">{title}</span>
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
      className="aspect-[2/3] w-full rounded-lg border border-border bg-surface object-cover"
    />
  )
}

export default function TitleCard({ item, favorite, saving, onToggleFavorite, onOpenLists }) {
  const details = formatTitleDetails(item)
  const name = formatTitleName(item)

  return (
    <li className="flex min-w-0 flex-col">
      <TitlePoster title={item.title} poster={item.poster} />
      <h2 className="mt-2 line-clamp-2 break-words text-sm font-semibold text-text">{item.title}</h2>
      {details && <p className="mt-0.5 truncate text-xs text-text-muted">{details}</p>}
      <div className="mt-auto flex gap-2 pt-2">
        <button
          type="button"
          aria-pressed={favorite}
          aria-disabled={saving}
          aria-label={`Favorito: ${name}`}
          onClick={onToggleFavorite}
          className={`${ACTION_CLASSES} w-10 shrink-0`}
        >
          <svg
            className={`h-5 w-5 ${favorite ? 'text-accent' : 'text-text-muted'}`}
            viewBox="0 0 24 24"
            fill={favorite ? 'currentColor' : 'none'}
            aria-hidden="true"
          >
            <path
              d="M12 3.5l2.6 5.3 5.9.9-4.2 4.1 1 5.8-5.3-2.8-5.3 2.8 1-5.8-4.2-4.1 5.9-.9L12 3.5Z"
              stroke="currentColor"
              strokeWidth="2"
              strokeLinejoin="round"
            />
          </svg>
        </button>
        <button
          type="button"
          aria-haspopup="dialog"
          aria-disabled={saving}
          aria-label={`Listas: ${name}`}
          onClick={onOpenLists}
          className={`${ACTION_CLASSES} min-w-0 flex-1 px-2`}
        >
          Listas
        </button>
      </div>
    </li>
  )
}
