import { useState } from 'react'
import { getSafePosterUrl } from '../../utils/titles.js'

/** Poster of a title or photo of a person, or their name when there is none or it fails. */
export default function Poster({ title, poster }) {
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
