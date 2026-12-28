import { useEffect, useRef, useState } from 'react'
import { createPortal } from 'react-dom'
import { Link, useMatch, useNavigate, useSearchParams } from 'react-router-dom'
import { useLists } from '../../context/ListsContext.jsx'
import { useLibrary } from '../../hooks/useLibrary.js'
import { findActiveEntry, getLibraryEntries, getListPath } from '../../utils/libraryEntries.js'
import { matchesListFilter } from '../../utils/listNames.js'
import { getMenuItemColors } from '../SideMenuLayout.jsx'
import LibraryActions from './LibraryActions.jsx'

const ENTRIES_ID = 'library-menu-entries'
const MIN_ENTRIES_TO_FILTER = 8
/** Each part of the group draws its piece of the line on the left. */
const GROUP_PART = 'ml-5.5 border-l border-border pl-3'

/**
 * The library in the side menu, with its lists below. The name opens the page, and only the arrow opens the group.
 * Its wrappers have no box (`contents`), so that the lists are an item of the menu column, the only one that shrinks.
 */
export default function LibraryMenu({ item }) {
  const createButtonRef = useRef(null)
  const listRef = useRef(null)
  const navigate = useNavigate()
  const { lists, listsFailed } = useLists()
  const library = useLibrary()
  const [searchParams] = useSearchParams()
  const inLibrary = Boolean(useMatch(item.to))
  const [open, setOpen] = useState(true)
  const [filterText, setFilterText] = useState('')

  const entries = getLibraryEntries(lists?.lists ?? [])
  const hasFilter = entries.length >= MIN_ENTRIES_TO_FILTER
  const [knownCount, setKnownCount] = useState(entries.length)
  if (entries.length !== knownCount) {
    setKnownCount(entries.length)
    // A new list must appear, wherever it was created. Without the field, its text could not be cleared.
    if (entries.length > knownCount || !hasFilter) {
      setFilterText('')
    }
  }
  const visibleEntries = entries.filter((entry) => matchesListFilter(entry.label, filterText))
  const filtering = visibleEntries.length < entries.length

  // Before the lists are known, a list of the URL is not taken for one that does not exist.
  const activeKnown = lists || !searchParams.has('list')
  const activeEntry = inLibrary && activeKnown ? findActiveEntry(entries, searchParams) : null
  const active = inLibrary && !open
  const activePath = activeEntry?.path

  useEffect(() => {
    // Not scrollIntoView, which also moves the page.
    const list = listRef.current
    const link = list.querySelector('[aria-current="page"]')
    if (!link) {
      return
    }
    const linkEnd = link.offsetTop + link.offsetHeight
    if (link.offsetTop < list.scrollTop || linkEnd > list.scrollTop + list.clientHeight) {
      list.scrollTop = link.offsetTop - (list.clientHeight - link.offsetHeight) / 2
    }
  }, [activePath, open, filtering])

  return (
    <div className="contents">
      <div
        className={`mb-1 flex items-center rounded-xl text-sm font-medium transition-colors ${getMenuItemColors(active)}`}
      >
        <Link
          to={item.to}
          aria-current={active ? 'page' : undefined}
          className={`flex min-w-0 flex-1 items-center gap-3 rounded-xl py-2.5 pl-3.5 ${
            inLibrary && open ? 'text-text' : ''
          }`}
        >
          {item.icon}
          <span>{item.label}</span>
        </Link>
        <button
          type="button"
          aria-expanded={open}
          aria-controls={ENTRIES_ID}
          aria-label="Listas da biblioteca"
          onClick={() => setOpen(!open)}
          className="mr-1.5 flex h-8 w-8 shrink-0 cursor-pointer items-center justify-center rounded-lg transition-colors hover:text-text"
        >
          <svg
            className={`h-4 w-4 transition-transform ${open ? '' : '-rotate-90'}`}
            viewBox="0 0 24 24"
            fill="none"
            aria-hidden="true"
          >
            <path
              d="M6 9l6 6 6-6"
              stroke="currentColor"
              strokeWidth="2"
              strokeLinecap="round"
              strokeLinejoin="round"
            />
          </svg>
        </button>
      </div>

      <div id={ENTRIES_ID} hidden={!open} className="contents">
        {hasFilter && (
          <div className={`${GROUP_PART} pb-1`}>
            <div className="relative">
              <svg
                className="pointer-events-none absolute left-2.5 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-text-muted"
                viewBox="0 0 24 24"
                fill="none"
                aria-hidden="true"
              >
                <circle cx="11" cy="11" r="7" stroke="currentColor" strokeWidth="2" />
                <path d="M20 20l-4-4" stroke="currentColor" strokeWidth="2" strokeLinecap="round" />
              </svg>
              <input
                type="search"
                autoComplete="off"
                aria-label="Filtrar listas"
                placeholder="Filtrar listas"
                value={filterText}
                onChange={(event) => setFilterText(event.target.value)}
                className="block w-full min-w-0 rounded-[10px] border border-border bg-canvas py-1.5 pl-8 pr-2.5 text-[13px] text-text placeholder:text-text-muted focus:border-accent focus:outline-none focus:ring-2 focus:ring-accent/25"
              />
            </div>
          </div>
        )}

        {/* Up to 3 entries are shorter than the minimum height, and show in full. */}
        <ul
          ref={listRef}
          className={`${GROUP_PART} relative -mr-2 space-y-0.5 overflow-y-auto py-0.5 pr-2 [scrollbar-width:thin] ${
            visibleEntries.length > 3 ? 'min-h-32' : 'shrink-0'
          }`}
        >
          {visibleEntries.map((entry, index) => (
            <li key={`${index}-${entry.path}`}>
              <Link
                to={entry.path}
                title={entry.label}
                aria-current={entry === activeEntry ? 'page' : undefined}
                className={`block truncate rounded-[10px] px-2.5 py-1.5 text-[13px] font-medium transition-colors ${getMenuItemColors(entry === activeEntry)}`}
              >
                {entry.label}
              </Link>
            </li>
          ))}
        </ul>

        <div className={`${GROUP_PART} mb-1`}>
          <div role="status">
            {visibleEntries.length === 0 && (
              <p className="px-2.5 py-1.5 text-xs text-text-muted">Nenhuma lista encontrada.</p>
            )}
          </div>
          {listsFailed && (
            <p className="px-2.5 py-1.5 text-xs text-text-muted">
              Não foi possível carregar as listas.
            </p>
          )}
          <button
            ref={createButtonRef}
            type="button"
            aria-haspopup="dialog"
            onClick={() => {
              library.clearError()
              library.setNameRequest({})
            }}
            className="block w-full cursor-pointer rounded-[10px] border border-transparent px-2.5 py-1.5 text-left text-[13px] font-medium text-text transition-colors hover:bg-surface-elevated"
          >
            + Nova lista
          </button>
        </div>
      </div>

      {/* Outside the side menu: a smaller window hides it, and an open dialog would block the page without being seen. */}
      {createPortal(
        <LibraryActions
          library={library}
          fallbackRef={createButtonRef}
          onListSaved={(name) => navigate(getListPath(name))}
        />,
        document.body,
      )}
    </div>
  )
}
