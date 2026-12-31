import { useCallback, useRef, useState } from 'react'
import { apiClient } from '../api/client.js'
import {
  addFavorite,
  getFavorites,
  orderFavorites,
  removeFavorite,
} from '../api/favorites.js'
import {
  addToList,
  createList,
  deleteList,
  orderList,
  removeFromList,
  renameList,
} from '../api/lists.js'
import { getMoviePlayback, getSeriesPlayback } from '../api/playback.js'
import { getRecipients, sendRecommendation } from '../api/recommendations.js'
import { useLists } from '../context/ListsContext.jsx'
import { FAVORITES_PATH } from '../utils/libraryEntries.js'
import { cleanListName, getListNameError } from '../utils/listNames.js'
import {
  EPISODE_NOT_FOUND_MESSAGE,
  MOVIE_NOT_FOUND_MESSAGE,
  POPUP_BLOCKED_MESSAGE,
  mapPlaybackError,
  navigatePlaybackTab,
  openPlaybackTab,
} from '../utils/playback.js'
import { getTitleKey, mapTitlesError, sortTitles } from '../utils/titles.js'

const LIST_KEY = 'list'
const ORDER_KEY = 'order'

/** What to say when a search result has no IMDb ID, or when it cannot be asked for. */
const ADD_ERRORS = {
  missing: (title) => `"${title}" não pode ser adicionado, porque não tem ID do IMDb.`,
  failed: (title) => `Não foi possível adicionar "${title}".`,
}
const PLAY_ERRORS = {
  missing: (title) => `"${title}" não pode ser reproduzido, porque não tem ID do IMDb.`,
  failed: (title) => `Não foi possível abrir "${title}".`,
}
const RECOMMEND_ERRORS = {
  missing: (title) => `"${title}" não pode ser recomendado, porque não tem ID do IMDb.`,
  failed: (title) => `Não foi possível recomendar "${title}".`,
}

function hasTitle(items, id) {
  return Boolean(id) && Boolean(items?.some((item) => item.id === id))
}

function getTitleError(error, item) {
  // The app can store an ID that the server does not accept here.
  return error?.status === 400
    ? `"${item.title}" só pode ser alterado na aplicação.`
    : `Não foi possível alterar "${item.title}". Tenta novamente.`
}

function getRecommendError(error, item) {
  switch (error?.status) {
    // The app can store a title that the server does not accept here.
    case 400:
      return `"${item.title}" não pode ser recomendado.`
    case 404:
      return 'Um dos utilizadores escolhidos já não existe.'
    default:
      return `Não foi possível recomendar "${item.title}". Tenta novamente.`
  }
}

function getMissingListError(name) {
  return `A lista "${name}" já não existe. Mudou de nome ou foi apagada na aplicação.`
}

function getNameError(error, name) {
  switch (error?.status) {
    case 400:
      return 'Este nome não pode ser usado'
    case 404:
      return getMissingListError(name)
    case 409:
      return 'Já existe uma lista com esse nome'
    default:
      return 'Não foi possível guardar a lista. Tenta novamente.'
  }
}

/**
 * The favorites and the lists, always as the server last answered, and the changes that a page can make in them.
 * `LibraryActions` shows its dialogs and messages.
 */
export function useLibrary() {
  const savingRef = useRef(new Set())
  const playingRef = useRef(new Set())
  // The last dialog asked for, as only that one opens when its title is ready.
  const dialogRequestRef = useRef(null)

  const { lists, setLists, loadLists } = useLists()
  const [favorites, setFavorites] = useState(null)
  // By search result, as only the titles of the library come with their IMDb ID.
  const [imdbIds, setImdbIds] = useState({})
  const [savingKeys, setSavingKeys] = useState(() => new Set())
  const [playingKeys, setPlayingKeys] = useState(() => new Set())
  // { path, ids } of the entry of the library whose new order is being saved.
  const [pendingOrder, setPendingOrder] = useState(null)

  const [listsItem, setListsItem] = useState(null)
  const [movieItem, setMovieItem] = useState(null)
  const [seriesItem, setSeriesItem] = useState(null)
  // { item, users } of the title being recommended.
  const [recommendRequest, setRecommendRequest] = useState(null)
  // { item } to create a list with a title, { name } to rename one, or {} to create an empty one.
  const [nameRequest, setNameRequest] = useState(null)
  const [deletingName, setDeletingName] = useState(null)
  const [errorMessage, setErrorMessage] = useState('')
  const [announcement, setAnnouncement] = useState('')

  const loadFavorites = useCallback(
    (options) => getFavorites(options).then((items) => setFavorites(items)),
    [],
  )

  /** After a failed change, shows what is stored. The message of the failure is already on the page. */
  const reload = (load) => {
    load().catch(() => {})
  }

  /** Runs one change at a time for each title. Another one that comes meanwhile does nothing. */
  const run = async (key, task) => {
    if (savingRef.current.has(key)) {
      return false
    }

    savingRef.current.add(key)
    setSavingKeys(new Set(savingRef.current))
    setErrorMessage('')
    setAnnouncement('')
    try {
      return await task()
    } finally {
      savingRef.current.delete(key)
      setSavingKeys(new Set(savingRef.current))
    }
  }

  const getImdbId = (item) => item.id ?? imdbIds[getTitleKey(item)]

  /** Asks for the IMDb ID of a search result only once. Null, with a message, when there is none. */
  const findImdbId = async (item, errors) => {
    const knownId = getImdbId(item)
    if (knownId) {
      return knownId
    }

    try {
      const response = await apiClient.get(`/titles/${item.type}/${item.tmdbId}/imdb-id`)
      if (response?.imdbId) {
        setImdbIds((current) => ({ ...current, [getTitleKey(item)]: response.imdbId }))
        return response.imdbId
      }
      setErrorMessage(errors.missing(item.title))
    } catch (error) {
      setErrorMessage(`${errors.failed(item.title)} ${mapTitlesError(error, 'Tenta novamente.')}`)
    }
    return null
  }

  const isFavorite = (item) => hasTitle(favorites, getImdbId(item))

  const toggleFavorite = (item) => {
    const removing = isFavorite(item)

    return run(getTitleKey(item), async () => {
      const id = await findImdbId(item, ADD_ERRORS)
      if (!id) {
        return
      }

      try {
        setFavorites(await (removing ? removeFavorite(id) : addFavorite(id, item)))
        setAnnouncement(
          removing ? `${item.title} foi removido dos favoritos.` : `${item.title} está nos favoritos.`,
        )
      } catch (error) {
        setErrorMessage(getTitleError(error, item))
        reload(loadFavorites)
      }
    })
  }

  const openLists = (item) =>
    run(getTitleKey(item), async () => {
      const request = {}
      dialogRequestRef.current = request

      if (!item.id) {
        if (!(await findImdbId(item, ADD_ERRORS))) {
          return
        }
        // With the ID known, the star can show its state. Without this answer it still works.
        reload(loadFavorites)
        try {
          await loadLists()
        } catch {
          setErrorMessage('Não foi possível carregar as listas. Tenta novamente.')
          return
        }
      }

      // Another title can have been asked for while this one was loading.
      if (dialogRequestRef.current === request) {
        setListsItem(item)
      }
    })

  /** Only for admins, as the server refuses the others. */
  const openRecommend = (item) =>
    run(getTitleKey(item), async () => {
      const request = {}
      dialogRequestRef.current = request

      if (!(await findImdbId(item, RECOMMEND_ERRORS))) {
        return
      }

      try {
        const users = await getRecipients()
        if (dialogRequestRef.current === request) {
          setRecommendRequest({ item, users })
        }
      } catch {
        setErrorMessage('Não foi possível carregar os utilizadores. Tenta novamente.')
      }
    })

  /** Closes the dialog once the title is sent. After a failure it stays open. */
  const recommend = (item, userIds, message) =>
    run(getTitleKey(item), async () => {
      try {
        await sendRecommendation(getImdbId(item), item, userIds, message)
        setAnnouncement(
          userIds.length === 1
            ? `${item.title} foi recomendado a 1 utilizador.`
            : `${item.title} foi recomendado a ${userIds.length} utilizadores.`,
        )
        // The user can have opened the dialog of another title meanwhile.
        setRecommendRequest((current) => (current?.item === item ? null : current))
      } catch (error) {
        setErrorMessage(getRecommendError(error, item))
      }
    })

  const setPlaying = (key, playing) => {
    if (playing) {
      playingRef.current.add(key)
    } else {
      playingRef.current.delete(key)
    }
    setPlayingKeys(new Set(playingRef.current))
  }

  /** Opens the tab at once, as a click of the dialog. Answers the result, or null for a repeated click. */
  const requestPlayback = async (item, request, notFoundMessage) => {
    const key = getTitleKey(item)

    if (playingRef.current.has(key)) {
      return null
    }

    setErrorMessage('')
    setAnnouncement('')

    const tab = openPlaybackTab()
    if (!tab) {
      return { ok: false, errorMessage: POPUP_BLOCKED_MESSAGE }
    }

    setPlaying(key, true)
    try {
      const response = await request()
      navigatePlaybackTab(tab, response.url)
      setAnnouncement(`A abrir o vídeo em ${response.sourceLabel}.`)
      return { ok: true }
    } catch (error) {
      tab.close()
      return { ok: false, errorMessage: mapPlaybackError(error, notFoundMessage) }
    } finally {
      setPlaying(key, false)
    }
  }

  const playMovie = (item, source) =>
    requestPlayback(
      item,
      () => getMoviePlayback(getImdbId(item), source),
      MOVIE_NOT_FOUND_MESSAGE,
    )

  const playEpisode = (item, season, episode, source) =>
    requestPlayback(
      item,
      () => getSeriesPlayback(getImdbId(item), season, episode, source),
      EPISODE_NOT_FOUND_MESSAGE,
    )

  /** Opens the dialog to play a title, once its IMDb ID is known. */
  const playItem = async (item) => {
    const key = getTitleKey(item)

    if (playingRef.current.has(key)) {
      return
    }

    const request = {}
    dialogRequestRef.current = request
    setErrorMessage('')
    setAnnouncement('')

    setPlaying(key, true)
    const id = await findImdbId(item, PLAY_ERRORS)
    setPlaying(key, false)

    if (!id || dialogRequestRef.current !== request) {
      return
    }

    if (item.type === 'series') {
      setSeriesItem(item)
    } else {
      setMovieItem(item)
    }
  }

  /** Whether the title is in one of the lists. */
  const isInList = (item, items) => hasTitle(items, getImdbId(item))

  /** A null `name` is the Watch List. */
  const setInList = (item, name, included) =>
    run(getTitleKey(item), async () => {
      const id = getImdbId(item)
      const label = name ?? 'Watch List'

      try {
        setLists(await (included ? addToList(name, id, item) : removeFromList(name, id)))
        setAnnouncement(
          included ? `${item.title} está em ${label}.` : `${item.title} foi retirado de ${label}.`,
        )
      } catch (error) {
        setErrorMessage(
          error?.status === 404 ? getMissingListError(label) : getTitleError(error, item),
        )
        reload(loadLists)
      }
    })

  /** The titles of an entry of the library, already in the order that is being saved, if any. */
  const getShownItems = (entry) =>
    pendingOrder?.path === entry.path ? sortTitles(entry.items, pendingOrder.ids) : entry.items

  /** Shows the new order at once. When it cannot be saved, the stored one comes back. */
  const saveOrder = (entry, ids) =>
    run(ORDER_KEY, async () => {
      const ofFavorites = entry.path === FAVORITES_PATH
      setPendingOrder({ path: entry.path, ids })

      try {
        if (ofFavorites) {
          setFavorites(await orderFavorites(ids))
        } else {
          setLists(await orderList(entry.listName ?? null, ids))
        }
        setAnnouncement(`A ordem de ${entry.label} foi guardada.`)
      } catch (error) {
        setErrorMessage(
          error?.status === 404
            ? getMissingListError(entry.label)
            : `Não foi possível guardar a ordem de ${entry.label}. Tenta novamente.`,
        )
        reload(ofFavorites ? loadFavorites : loadLists)
      } finally {
        setPendingOrder(null)
      }
    })

  const createWithTitle = async (name, item) => {
    setLists(await createList(name))
    if (!item) {
      return
    }

    try {
      setLists(await addToList(name, getImdbId(item), item))
    } catch (error) {
      setErrorMessage(`A lista "${name}" foi criada sem o título. ${getTitleError(error, item)}`)
      reload(loadLists)
    }
  }

  /** Creates or renames, as `nameRequest` says. Answers the name of the list, or null when the dialog must stay open. */
  const saveName = async (text) => {
    const { item, name: currentName } = nameRequest
    const name = cleanListName(text)
    const nameError = getListNameError(name)
    if (nameError) {
      setErrorMessage(nameError)
      return null
    }

    const saved = await run(item ? getTitleKey(item) : LIST_KEY, async () => {
      try {
        if (currentName === undefined) {
          await createWithTitle(name, item)
          setAnnouncement(`A lista ${name} foi criada.`)
        } else {
          setLists(await renameList(currentName, name))
          setAnnouncement(`A lista ${currentName} chama-se agora ${name}.`)
        }
        return true
      } catch (error) {
        setErrorMessage(getNameError(error, currentName))
        reload(loadLists)
        return false
      }
    })

    return saved ? name : null
  }

  /** Deletes the list of `deletingName`. Answers false when the dialog must stay open. */
  const confirmDelete = () =>
    run(LIST_KEY, async () => {
      try {
        setLists(await deleteList(deletingName))
        setAnnouncement(`A lista ${deletingName} foi apagada.`)
        return true
      } catch (error) {
        setErrorMessage(
          error?.status === 404
            ? getMissingListError(deletingName)
            : 'Não foi possível apagar a lista. Tenta novamente.',
        )
        reload(loadLists)
        return false
      }
    })

  return {
    favorites,
    lists,
    listsItem,
    movieItem,
    seriesItem,
    recommendRequest,
    nameRequest,
    deletingName,
    errorMessage,
    announcement,
    savingList: savingKeys.has(LIST_KEY),
    savingOrder: savingKeys.has(ORDER_KEY),
    loadFavorites,
    loadLists,
    getImdbId,
    isSaving: (item) => savingKeys.has(getTitleKey(item)),
    isPlaying: (item) => playingKeys.has(getTitleKey(item)),
    isFavorite,
    isInList,
    toggleFavorite,
    openLists,
    openRecommend,
    recommend,
    playItem,
    playMovie,
    playEpisode,
    setInList,
    getShownItems,
    saveOrder,
    saveName,
    confirmDelete,
    setListsItem,
    setMovieItem,
    setSeriesItem,
    setRecommendRequest,
    setNameRequest,
    setDeletingName,
    clearError: () => setErrorMessage(''),
  }
}
