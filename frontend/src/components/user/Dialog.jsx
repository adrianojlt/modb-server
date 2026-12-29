import { useEffect, useId, useRef } from 'react'
import { useFocusFallback } from '../../hooks/useFocusFallback.js'

/** The browser lets Tab go from a modal dialog to its own controls: go around inside the dialog instead. */
function keepFocusInside(event) {
  if (event.key !== 'Tab') {
    return
  }

  const dialog = event.currentTarget
  const controls = [...dialog.querySelectorAll('button, input, select')]
  const first = controls[0]
  const last = controls[controls.length - 1]

  if (event.shiftKey && (event.target === first || event.target === dialog)) {
    event.preventDefault()
    last.focus()
  } else if (!event.shiftKey && event.target === last) {
    event.preventDefault()
    first.focus()
  }
}

/**
 * Modal dialog, open while it is on the page. The focus goes back to what opened it or, when that is gone, to
 * `fallbackRef`. The first control in `children` gets the focus.
 */
export default function Dialog({
  title,
  description,
  errorMessage,
  announcement,
  fallbackRef,
  onClose,
  children,
}) {
  const id = useId()
  const dialogRef = useRef(null)
  const focusProps = useFocusFallback(dialogRef)

  useEffect(() => {
    const dialog = dialogRef.current
    const opener = document.activeElement
    const fallback = fallbackRef.current
    dialog.showModal()

    return () => {
      dialog.close()
      const target = opener?.isConnected ? opener : fallback
      target?.focus({ preventScroll: true })
    }
  }, [fallbackRef])

  return (
    <dialog
      ref={dialogRef}
      tabIndex={-1}
      aria-labelledby={`${id}-title`}
      aria-describedby={description ? `${id}-description` : undefined}
      onKeyDown={keepFocusInside}
      onCancel={(event) => {
        event.preventDefault()
        onClose()
      }}
      onClose={(event) => {
        // The browser can close it without asking, for example with a second Esc.
        if (!event.currentTarget.open) {
          onClose()
        }
      }}
      {...focusProps}
      className="m-auto max-h-[85dvh] w-[calc(100%-2rem)] max-w-md overflow-y-auto overscroll-contain rounded-2xl border border-border bg-surface p-5 text-text shadow-2xl shadow-black/40 backdrop:bg-black/70 focus:outline-none"
    >
      <h2 id={`${id}-title`} className="text-lg font-bold tracking-tight">
        {title}
      </h2>
      {description && (
        <p
          id={`${id}-description`}
          className="mt-1 whitespace-pre-line break-words text-sm text-text-muted"
        >
          {description}
        </p>
      )}

      <div className="mt-4 space-y-4">
        {errorMessage && (
          <p
            role="alert"
            className="break-words rounded-xl border border-danger/30 bg-danger/10 px-3.5 py-2.5 text-sm text-danger"
          >
            {errorMessage}
          </p>
        )}
        {children}
      </div>

      <p role="status" className="sr-only">
        {announcement}
      </p>
    </dialog>
  )
}
