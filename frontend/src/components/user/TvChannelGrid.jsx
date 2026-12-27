import { useState } from 'react'
import { Link } from 'react-router-dom'

/** Logo of a channel, or a TV icon when there is none or it fails. The space is always the same. */
function ChannelLogo({ logo }) {
  const [failed, setFailed] = useState(false)

  if (!logo || failed) {
    return (
      <svg className="h-14 w-full p-2 text-text-subtle" viewBox="0 0 24 24" fill="none" aria-hidden="true">
        <path
          d="M7 2l5 5 5-5M4 7h16a2 2 0 0 1 2 2v11a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V9a2 2 0 0 1 2-2Z"
          stroke="currentColor"
          strokeWidth="2"
          strokeLinecap="round"
          strokeLinejoin="round"
        />
      </svg>
    )
  }

  return (
    <img
      src={`${import.meta.env.BASE_URL}tv-logos/${logo}`}
      alt=""
      loading="lazy"
      onError={() => setFailed(true)}
      className="h-14 w-full object-contain"
    />
  )
}

/** Each channel opens in a new tab, so that the list stays as it is. */
export default function TvChannelGrid({ channels }) {
  return (
    <ul className="grid grid-cols-2 gap-3 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5">
      {channels.map((channel) => (
        <li key={channel.id} className="min-w-0">
          <Link
            to={`/tv/${channel.id}`}
            target="_blank"
            rel="noopener"
            className="flex h-full flex-col gap-3 rounded-xl border border-border bg-surface p-3 transition-colors hover:border-border-strong hover:bg-surface-elevated"
          >
            <ChannelLogo logo={channel.logo} />
            <span className="line-clamp-2 break-words text-center text-sm font-semibold text-text">
              {channel.name}
            </span>
          </Link>
        </li>
      ))}
    </ul>
  )
}
