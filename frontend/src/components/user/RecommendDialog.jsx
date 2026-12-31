import { useId, useState } from 'react'
import { useAuth } from '../../context/AuthContext.jsx'
import { formatTitleName } from '../../utils/titles.js'
import Dialog from './Dialog.jsx'
import DialogButton from './DialogButton.jsx'

const MAX_MESSAGE_LENGTH = 200

function getUserName({ displayName, email }) {
  return displayName || email
}

/** Chooses who gets a title, with a message if wanted. Stays open, with the choices, until the title is sent. */
export default function RecommendDialog({ library, item, users, errorMessage, fallbackRef, onClose }) {
  const id = useId()
  const { user: ownUser } = useAuth()
  const [chosenIds, setChosenIds] = useState(() => new Set())
  const [message, setMessage] = useState('')
  const saving = library.isSaving(item)
  const canSend = chosenIds.size > 0 && !saving

  const options = [
    { id: ownUser.id, label: `${getUserName(ownUser)} (eu)`, pending: false },
    ...users
      .filter((user) => user.id !== ownUser.id)
      .map((user) => ({
        id: user.id,
        label: getUserName(user),
        pending: user.role === 'PENDING',
      })),
  ]

  const toggleUser = (userId) => {
    const nextIds = new Set(chosenIds)
    if (!nextIds.delete(userId)) {
      nextIds.add(userId)
    }
    setChosenIds(nextIds)
  }

  const handleSubmit = (event) => {
    event.preventDefault()
    if (canSend) {
      library.recommend(item, [...chosenIds], message)
    }
  }

  return (
    <Dialog
      title="Recomendar"
      description={formatTitleName(item)}
      errorMessage={errorMessage}
      fallbackRef={fallbackRef}
      onClose={onClose}
    >
      <form onSubmit={handleSubmit} noValidate aria-busy={saving} className="space-y-4">
        <fieldset>
          <legend className="mb-1.5 text-sm font-medium text-text">Utilizadores</legend>
          <ul className="space-y-1">
            {options.map((option) => (
              <li key={option.id}>
                <label className="flex cursor-pointer items-center gap-3 rounded-lg px-2 py-2.5 text-sm transition-colors hover:bg-surface-elevated">
                  <input
                    type="checkbox"
                    checked={chosenIds.has(option.id)}
                    onChange={() => toggleUser(option.id)}
                    className="h-5 w-5 shrink-0 cursor-pointer accent-accent"
                  />
                  <span className="min-w-0 break-words">{option.label}</span>
                  {option.pending && (
                    <span className="ml-auto shrink-0 rounded-full border border-dashed border-warning px-2.5 py-0.5 text-[11px] font-semibold text-warning">
                      Pendente
                    </span>
                  )}
                </label>
              </li>
            ))}
          </ul>
        </fieldset>

        <div>
          <label htmlFor={`${id}-message`} className="mb-1.5 block text-sm font-medium text-text">
            Mensagem (opcional)
          </label>
          <input
            id={`${id}-message`}
            type="text"
            autoComplete="off"
            maxLength={MAX_MESSAGE_LENGTH}
            aria-describedby={`${id}-message-hint`}
            value={message}
            onChange={(event) => setMessage(event.target.value)}
            className="w-full min-w-0 rounded-xl border border-border bg-canvas px-3.5 py-2.5 text-sm text-text focus:border-accent focus:outline-none focus:ring-2 focus:ring-accent/25"
          />
          <p id={`${id}-message-hint`} className="mt-1.5 text-xs text-text-muted">
            Até {MAX_MESSAGE_LENGTH} caracteres.
          </p>
        </div>

        <div className="flex flex-wrap justify-end gap-2">
          <DialogButton onClick={onClose}>Cancelar</DialogButton>
          <DialogButton type="submit" variant="primary" aria-disabled={!canSend}>
            {saving ? 'A recomendar...' : 'Recomendar'}
          </DialogButton>
        </div>
      </form>
    </Dialog>
  )
}
