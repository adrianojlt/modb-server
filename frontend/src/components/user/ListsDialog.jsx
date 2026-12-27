import { formatTitleName } from '../../utils/titles.js'
import Dialog from './Dialog.jsx'
import DialogButton from './DialogButton.jsx'

/** Puts a title in the Watch List and in the lists of the user, or takes it out, as each box is checked. */
export default function ListsDialog({ library, item, errorMessage, fallbackRef, onClose }) {
  const saving = library.isSaving(item)
  const options = [
    { name: null, label: 'Watch List', items: library.lists.watchList },
    ...library.lists.lists.map(({ name, items }) => ({ name, label: name, items })),
  ]

  return (
    <Dialog
      title="Listas"
      description={formatTitleName(item)}
      errorMessage={errorMessage}
      announcement={library.announcement}
      fallbackRef={fallbackRef}
      onClose={onClose}
    >
      <ul aria-busy={saving} className="space-y-1">
        {options.map(({ name, label, items }, index) => {
          const checked = library.isInList(item, items)

          return (
            <li key={`${index}-${label}`}>
              <label
                className={`flex cursor-pointer items-center gap-3 rounded-lg px-2 py-2.5 text-sm transition-colors hover:bg-surface-elevated ${
                  saving ? 'opacity-60' : ''
                }`}
              >
                <input
                  type="checkbox"
                  checked={checked}
                  aria-disabled={saving}
                  onChange={() => library.setInList(item, name, !checked)}
                  className="h-5 w-5 shrink-0 cursor-pointer accent-accent"
                />
                <span className="min-w-0 break-words">{label}</span>
              </label>
            </li>
          )
        })}
      </ul>

      <div className="flex flex-wrap justify-between gap-2">
        <DialogButton
          aria-disabled={saving}
          aria-label={`Nova lista... com ${item.title}`}
          onClick={() => {
            if (!saving) {
              library.clearError()
              library.setNameRequest({ item })
            }
          }}
        >
          Nova lista...
        </DialogButton>
        <DialogButton onClick={onClose}>Fechar</DialogButton>
      </div>
    </Dialog>
  )
}
