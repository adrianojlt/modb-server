import { useRef, useState } from 'react'
import Dialog from './Dialog.jsx'
import DialogButton from './DialogButton.jsx'

/** Asks for the name of a new list, or for another one for `currentName`. Stays open until the name is saved. */
export default function ListNameDialog({
  currentName,
  saving,
  errorMessage,
  fallbackRef,
  onSave,
  onSaved,
  onClose,
}) {
  const inputRef = useRef(null)
  const [text, setText] = useState(currentName ?? '')
  const renaming = currentName !== undefined

  const handleSubmit = async (event) => {
    event.preventDefault()
    const form = event.currentTarget

    const savedName = await onSave(text)
    // The user can have closed the dialog or left the page meanwhile.
    if (!form.isConnected) {
      return
    }
    if (savedName === null) {
      inputRef.current?.focus()
    } else {
      onSaved(savedName)
    }
  }

  return (
    <Dialog
      title={renaming ? 'Mudar nome' : 'Nova lista'}
      description={renaming ? currentName : undefined}
      errorMessage={errorMessage}
      fallbackRef={fallbackRef}
      onClose={onClose}
    >
      <form onSubmit={handleSubmit} noValidate className="space-y-4">
        <input
          ref={inputRef}
          type="text"
          autoComplete="off"
          aria-label="Nome da lista"
          placeholder="Nome da lista"
          value={text}
          onChange={(event) => setText(event.target.value)}
          aria-invalid={Boolean(errorMessage)}
          className="w-full min-w-0 rounded-xl border border-border bg-canvas px-3.5 py-2.5 text-sm text-text placeholder:text-text-subtle focus:border-accent focus:outline-none focus:ring-2 focus:ring-accent/25"
        />
        <div className="flex flex-wrap justify-end gap-2">
          <DialogButton onClick={onClose}>Cancelar</DialogButton>
          <DialogButton type="submit" variant="primary" aria-disabled={saving}>
            {renaming ? 'Guardar' : 'Criar'}
          </DialogButton>
        </div>
      </form>
    </Dialog>
  )
}
