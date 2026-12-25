export default function PortalShell({ title, subtitle, children, footer }) {
  return (
    <div className="min-h-screen bg-canvas text-text flex flex-col items-center justify-center px-4 py-10">
      <div className="w-full max-w-md">
        <header className="mb-7 text-center">
          <div className="inline-flex items-center gap-1 rounded-xl bg-surface px-3.5 py-2 border border-border shadow-sm">
            <span className="text-2xl font-extrabold tracking-tight text-text">Mo</span>
            <span className="rounded-md bg-accent px-1.5 py-0.5 text-2xl font-extrabold leading-none tracking-tight text-on-accent">
              Db
            </span>
          </div>
          {title && (
            <h1 className="mt-5 text-2xl font-bold tracking-tight text-text">{title}</h1>
          )}
          {subtitle && (
            <p className="mt-2 text-sm text-text-muted">{subtitle}</p>
          )}
        </header>

        <main className="rounded-2xl border border-border bg-surface p-6 sm:p-8 shadow-2xl shadow-black/40">
          {children}
        </main>

        {footer && (
          <div className="mt-5 text-center text-xs text-text-subtle">
            {footer}
          </div>
        )}
      </div>
    </div>
  )
}
