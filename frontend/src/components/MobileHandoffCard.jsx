import { useEffect, useRef } from 'react'

export default function MobileHandoffCard({
  deepLink,
  accountEmail = null,
  onSwitchAccount = null,
}) {
  const redirectedLinkRef = useRef(null)

  useEffect(() => {
    if (!deepLink || redirectedLinkRef.current === deepLink) {
      return
    }
    redirectedLinkRef.current = deepLink
    window.location.assign(deepLink)
  }, [deepLink])

  return (
    <div className="text-center space-y-5">
      <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-full bg-accent/15 text-accent">
        <svg className="h-6 w-6" viewBox="0 0 24 24" fill="none" aria-hidden="true">
          <path
            d="M5 13l4 4L19 7"
            stroke="currentColor"
            strokeWidth="2.5"
            strokeLinecap="round"
            strokeLinejoin="round"
          />
        </svg>
      </div>

      <div className="space-y-1.5">
        <h2 className="text-lg font-semibold text-text">Sessão iniciada</h2>
        <p className="text-sm text-text-muted">
          A abrir a aplicação MoDb. Se não abrir automaticamente, toca no botão abaixo.
        </p>
        {accountEmail && (
          <p className="pt-1 text-xs text-text-subtle">Conta: {accountEmail}</p>
        )}
      </div>

      <a
        href={deepLink}
        className="flex w-full items-center justify-center rounded-xl bg-accent px-4 py-3 text-sm font-semibold text-on-accent transition-colors hover:bg-accent-hover active:bg-accent-active"
      >
        Abrir MoDb
      </a>

      {onSwitchAccount && (
        <button
          type="button"
          onClick={onSwitchAccount}
          className="w-full rounded-xl border border-border px-4 py-2.5 text-sm font-medium text-text-muted transition-colors hover:border-border-strong hover:text-text cursor-pointer"
        >
          Usar outra conta
        </button>
      )}
    </div>
  )
}
