import Dialog from './Dialog.jsx'
import DialogButton from './DialogButton.jsx'

export default function DeleteListDialog({
  name,
  saving,
  errorMessage,
  fallbackRef,
  onDelete,
  onDeleted,
  onClose,
}) {
  const handleDelete = async (event) => {
    const button = event.currentTarget

    // The user can have closed the dialog or left the page meanwhile.
    if ((await onDelete()) && button.isConnected) {
      onDeleted()
    }
  }

  return (
    <Dialog
      title="Apagar lista?"
      description={`${name}\n\nAs outras listas não mudam.`}
      errorMessage={errorMessage}
      fallbackRef={fallbackRef}
      onClose={onClose}
    >
      <div className="flex flex-wrap justify-end gap-2">
        <DialogButton onClick={onClose}>Cancelar</DialogButton>
        <DialogButton
          variant="danger"
          aria-disabled={saving}
          aria-label={`Apagar: ${name}`}
          onClick={handleDelete}
        >
          Apagar
        </DialogButton>
      </div>
    </Dialog>
  )
}
