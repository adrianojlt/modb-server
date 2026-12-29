import { useEffect, useRef, useState } from 'react'
import { formatTitleName } from '../../utils/titles.js'
import Dialog from './Dialog.jsx'
import DialogButton from './DialogButton.jsx'
import SourceSelect from './SourceSelect.jsx'

/** Chooses the source of a movie, then opens its video in a new tab. */
export default function MovieDialog({
  item,
  playing,
  sources = [],
  sourceKey,
  onSourceChange,
  fallbackRef,
  onPlay,
  onClose,
}) {
  const mountedRef = useRef(false)
  const [errorMessage, setErrorMessage] = useState('')
  const [submitting, setSubmitting] = useState(false)
  const busy = submitting || playing

  useEffect(() => {
    mountedRef.current = true

    return () => {
      mountedRef.current = false
    }
  }, [])

  const handleSourceChange = (nextSource) => {
    if (busy) {
      return
    }

    setErrorMessage('')
    onSourceChange?.(nextSource)
  }

  const handlePlay = async () => {
    if (busy) {
      return
    }

    setErrorMessage('')
    setSubmitting(true)

    const result = await onPlay()

    if (!mountedRef.current) {
      return
    }

    if (result?.ok) {
      onClose()
      return
    }

    setSubmitting(false)

    if (result?.errorMessage) {
      setErrorMessage(result.errorMessage)
    }
  }

  return (
    <Dialog
      title="Escolher fonte"
      description={formatTitleName(item)}
      errorMessage={errorMessage}
      fallbackRef={fallbackRef}
      onClose={onClose}
    >
      {sources.length > 0 && (
        <SourceSelect
          value={sourceKey}
          sources={sources}
          disabled={busy}
          onChange={handleSourceChange}
        />
      )}

      <div className="flex flex-wrap justify-end gap-2">
        <DialogButton onClick={onClose}>Fechar</DialogButton>
        <DialogButton
          variant="primary"
          disabled={busy || sources.length === 0}
          aria-disabled={busy || sources.length === 0}
          onClick={handlePlay}
        >
          Ver
        </DialogButton>
      </div>
    </Dialog>
  )
}
