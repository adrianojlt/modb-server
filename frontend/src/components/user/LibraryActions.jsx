import DeleteListDialog from './DeleteListDialog.jsx'
import EpisodeDialog from './EpisodeDialog.jsx'
import ListNameDialog from './ListNameDialog.jsx'
import ListsDialog from './ListsDialog.jsx'
import MovieDialog from './MovieDialog.jsx'
import RecommendDialog from './RecommendDialog.jsx'

/** The messages and the dialogs of `useLibrary`. The error goes in the dialog that is open, if any. */
export default function LibraryActions({
  library,
  fallbackRef,
  playbackSources = [],
  playbackSource = '',
  playbackOverride = null,
  onPlaybackSourceChange,
  onListSaved,
  onListDeleted,
}) {
  const {
    listsItem,
    movieItem,
    seriesItem,
    recommendRequest,
    nameRequest,
    deletingName,
    errorMessage,
  } = library
  const dialogOpen = Boolean(
    listsItem ||
      movieItem ||
      seriesItem ||
      recommendRequest ||
      nameRequest ||
      deletingName !== null,
  )

  const close = (setDialog) => () => {
    library.clearError()
    setDialog(null)
  }

  return (
    <>
      <p role="status" className="sr-only">
        {library.announcement}
      </p>

      {errorMessage && !dialogOpen && (
        <div className="sticky bottom-4 z-10 flex items-center justify-between gap-3 rounded-2xl border border-danger/40 bg-surface-elevated p-4 shadow-2xl shadow-black/40">
          <p role="alert" className="min-w-0 break-words text-sm text-danger">
            {errorMessage}
          </p>
          <button
            type="button"
            aria-label="Fechar a mensagem"
            onClick={library.clearError}
            className="shrink-0 cursor-pointer rounded-lg border border-border bg-canvas px-3 py-1.5 text-xs font-semibold text-text transition-colors hover:border-border-strong"
          >
            Fechar
          </button>
        </div>
      )}

      {listsItem && (
        <ListsDialog
          library={library}
          item={listsItem}
          errorMessage={nameRequest ? '' : errorMessage}
          fallbackRef={fallbackRef}
          onClose={close(library.setListsItem)}
        />
      )}

      {movieItem && (
        <MovieDialog
          item={movieItem}
          playing={library.isPlaying(movieItem)}
          sources={playbackSources}
          sourceKey={playbackSource}
          onSourceChange={onPlaybackSourceChange}
          fallbackRef={fallbackRef}
          onPlay={() => library.playMovie(movieItem, playbackOverride)}
          onClose={() => {
            library.clearError()
            library.setMovieItem(null)
          }}
        />
      )}

      {seriesItem && (
        <EpisodeDialog
          item={seriesItem}
          imdbId={library.getImdbId(seriesItem)}
          playing={library.isPlaying(seriesItem)}
          sources={playbackSources}
          sourceKey={playbackSource}
          onSourceChange={onPlaybackSourceChange}
          fallbackRef={fallbackRef}
          onPlay={(season, episode) =>
            library.playEpisode(seriesItem, season, episode, playbackOverride)
          }
          onClose={() => {
            library.clearError()
            library.setSeriesItem(null)
          }}
        />
      )}

      {recommendRequest && (
        <RecommendDialog
          library={library}
          item={recommendRequest.item}
          users={recommendRequest.users}
          errorMessage={errorMessage}
          fallbackRef={fallbackRef}
          onClose={close(library.setRecommendRequest)}
        />
      )}

      {nameRequest && (
        <ListNameDialog
          currentName={nameRequest.name}
          saving={nameRequest.item ? library.isSaving(nameRequest.item) : library.savingList}
          errorMessage={errorMessage}
          fallbackRef={fallbackRef}
          onSave={library.saveName}
          onSaved={(name) => {
            library.setNameRequest(null)
            // A list created for a title does not take the user away from it.
            if (!nameRequest.item) {
              onListSaved(name)
            }
          }}
          onClose={close(library.setNameRequest)}
        />
      )}

      {deletingName !== null && (
        <DeleteListDialog
          name={deletingName}
          saving={library.savingList}
          errorMessage={errorMessage}
          fallbackRef={fallbackRef}
          onDelete={library.confirmDelete}
          onDeleted={() => {
            library.setDeletingName(null)
            onListDeleted()
          }}
          onClose={close(library.setDeletingName)}
        />
      )}
    </>
  )
}
