import { formatTitleDetails, formatTitleName } from '../../utils/titles.js'
import Poster from './Poster.jsx'

const ACTION_CLASSES =
  'inline-flex h-10 items-center justify-center rounded-lg border border-border bg-surface text-xs font-medium text-text transition-colors hover:border-border-strong aria-disabled:cursor-not-allowed aria-disabled:opacity-60'

/** `cardRef`, `style`, `dragging` and `handleProps` are only for a card that can be moved. */
export default function TitleCard({
  item,
  favorite,
  saving,
  playing,
  onToggleFavorite,
  onOpenLists,
  onRecommend,
  onPlay,
  cardRef,
  style,
  dragging,
  handleProps,
}) {
  const details = formatTitleDetails(item)
  const name = formatTitleName(item)

  return (
    <li
      ref={cardRef}
      style={style}
      className={`flex min-w-0 flex-col ${dragging ? 'relative z-10 opacity-80' : ''}`}
    >
      <Poster title={item.title} poster={item.poster} />
      {/* It can get the focus when it is the first of the titles that "Carregar mais" adds. */}
      <h2 tabIndex={-1} className="mt-2 line-clamp-2 break-words text-sm font-semibold text-text">
        {item.title}
      </h2>
      {details && <p className="mt-0.5 truncate text-xs text-text-muted">{details}</p>}
      <div className="mt-auto space-y-2 pt-2">
        {onPlay && (
          <button
            type="button"
            // Not `disabled`, which would take the focus away before the dialog can give it back.
            aria-disabled={playing}
            aria-label={`Ver: ${name}`}
            onClick={onPlay}
            className={`${ACTION_CLASSES} w-full cursor-pointer px-2`}
          >
            Ver
          </button>
        )}
        <div className="flex gap-2">
          <button
            type="button"
            aria-pressed={favorite}
            aria-disabled={saving}
            aria-label={`Favorito: ${name}`}
            onClick={onToggleFavorite}
            className={`${ACTION_CLASSES} w-10 shrink-0 cursor-pointer`}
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
            className={`${ACTION_CLASSES} min-w-0 flex-1 cursor-pointer px-2`}
          >
            Listas
          </button>
          {handleProps && (
            <button
              type="button"
              {...handleProps}
              aria-label={`Mover: ${name}`}
              className={`${ACTION_CLASSES} w-10 shrink-0 cursor-grab touch-none`}
            >
              <svg
                className="h-5 w-5 text-text-muted"
                viewBox="0 0 24 24"
                fill="currentColor"
                aria-hidden="true"
              >
                <circle cx="9" cy="6" r="1.75" />
                <circle cx="15" cy="6" r="1.75" />
                <circle cx="9" cy="12" r="1.75" />
                <circle cx="15" cy="12" r="1.75" />
                <circle cx="9" cy="18" r="1.75" />
                <circle cx="15" cy="18" r="1.75" />
              </svg>
            </button>
          )}
        </div>
        {onRecommend && (
          <button
            type="button"
            aria-haspopup="dialog"
            aria-disabled={saving}
            aria-label={`Recomendar: ${name}`}
            onClick={onRecommend}
            className={`${ACTION_CLASSES} w-full cursor-pointer px-2`}
          >
            Recomendar
          </button>
        )}
      </div>
    </li>
  )
}
