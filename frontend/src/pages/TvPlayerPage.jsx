import { useEffect, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import PortalShell from '../components/PortalShell.jsx'
import channels from '../data/tvChannels.json'
import { getSourceUrls, parseChannelId } from '../utils/tvChannels.js'

const BAR_BUTTON_CLASSES =
  'cursor-pointer rounded-lg border border-border bg-canvas px-2.5 py-1.5 text-xs font-medium text-text transition-colors hover:border-border-strong'

function TvPlayer({ channelName, sourceUrls }) {
  const [sourceIndex, setSourceIndex] = useState(0)
  const [reloadCount, setReloadCount] = useState(0)
  const [noteVisible, setNoteVisible] = useState(true)

  const sourceUrl = sourceUrls[sourceIndex]

  return (
    <div data-full-window className="flex h-dvh flex-col bg-canvas text-text">
      <header className="flex flex-wrap items-center gap-2 border-b border-border bg-surface px-3 py-2">
        <Link to="/tv" className={`inline-flex shrink-0 items-center gap-1 ${BAR_BUTTON_CLASSES}`}>
          <svg className="h-4 w-4" viewBox="0 0 24 24" fill="none" aria-hidden="true">
            <path
              d="M15 5l-7 7 7 7"
              stroke="currentColor"
              strokeWidth="2"
              strokeLinecap="round"
              strokeLinejoin="round"
            />
          </svg>
          Canais
        </Link>

        <h1 className="min-w-32 flex-1 truncate text-sm font-semibold" title={channelName}>
          {channelName}
        </h1>

        <div className="flex flex-wrap items-center gap-2">
          {sourceUrls.length > 1 && (
            <div
              role="group"
              aria-label="Fonte do canal"
              className="inline-flex rounded-lg border border-border bg-canvas p-0.5"
            >
              {sourceUrls.map((url, index) => (
                <button
                  key={url}
                  type="button"
                  aria-pressed={index === sourceIndex}
                  onClick={() => setSourceIndex(index)}
                  className={`cursor-pointer rounded-md px-2.5 py-1 text-xs font-semibold transition-colors ${
                    index === sourceIndex
                      ? 'bg-accent text-on-accent'
                      : 'text-text-muted hover:text-text'
                  }`}
                >
                  {`Fonte ${index + 1}`}
                </button>
              ))}
            </div>
          )}

          <button
            type="button"
            onClick={() => setReloadCount((count) => count + 1)}
            className={BAR_BUTTON_CLASSES}
          >
            Recarregar
          </button>

          <a
            href={sourceUrl}
            target="_blank"
            rel="noopener noreferrer"
            className={BAR_BUTTON_CLASSES}
          >
            Abrir no site original <span className="text-text-muted">(tem anúncios e popups)</span>
          </a>
        </div>
      </header>

      {noteVisible && (
        <div className="flex items-center justify-between gap-3 border-b border-border bg-surface-elevated px-3 py-1.5 text-xs text-text-muted">
          <p>Se a imagem parar, espera uns segundos ou carrega em Recarregar.</p>
          <button
            type="button"
            aria-label="Fechar aviso"
            onClick={() => setNoteVisible(false)}
            className="shrink-0 cursor-pointer rounded-md p-1 transition-colors hover:text-text"
          >
            <svg className="h-4 w-4" viewBox="0 0 24 24" fill="none" aria-hidden="true">
              <path
                d="M6 6l12 12M18 6L6 18"
                stroke="currentColor"
                strokeWidth="2"
                strokeLinecap="round"
              />
            </svg>
          </button>
        </div>
      )}

      {/* Without allow-popups, allow-top-navigation and allow-modals, the ads cannot open other pages. */}
      <iframe
        key={`${sourceUrl}-${reloadCount}`}
        src={sourceUrl}
        title={channelName}
        sandbox="allow-scripts allow-same-origin"
        referrerPolicy="no-referrer"
        allow="autoplay; fullscreen"
        className="min-h-0 w-full flex-1 bg-black"
      />
    </div>
  )
}

export default function TvPlayerPage() {
  const id = parseChannelId(useParams().id)
  // The favorites can have channels that are not in the catalog.
  const channelName =
    id === null
      ? 'Canal inválido'
      : (channels.find((channel) => channel.id === id)?.name ?? `Canal ${id}`)

  useEffect(() => {
    const previousTitle = document.title
    document.title = channelName

    return () => {
      document.title = previousTitle
    }
  }, [channelName])

  if (id === null) {
    return (
      <PortalShell title={channelName}>
        <Link
          to="/tv"
          className="flex w-full items-center justify-center rounded-xl bg-accent px-4 py-3 text-sm font-semibold text-on-accent transition-colors hover:bg-accent-hover active:bg-accent-active"
        >
          Ver os canais
        </Link>
      </PortalShell>
    )
  }

  return <TvPlayer key={id} channelName={channelName} sourceUrls={getSourceUrls(id)} />
}
