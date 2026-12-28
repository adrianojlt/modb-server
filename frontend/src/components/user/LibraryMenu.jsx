import { useRef, useState } from 'react'
import { createPortal } from 'react-dom'
import { Link, useMatch, useNavigate, useSearchParams } from 'react-router-dom'
import { useLists } from '../../context/ListsContext.jsx'
import { useLibrary } from '../../hooks/useLibrary.js'
import { findActiveEntry, getLibraryEntries, getListPath } from '../../utils/libraryEntries.js'
import { getMenuItemColors } from '../SideMenuLayout.jsx'
import LibraryActions from './LibraryActions.jsx'

const ENTRIES_ID = 'library-menu-entries'

/** The library in the side menu, with its lists below. The name opens the page, and only the arrow opens the group. */
export default function LibraryMenu({ item }) {
  const createButtonRef = useRef(null)
  const navigate = useNavigate()
  const { lists, listsFailed } = useLists()
  const library = useLibrary()
  const [searchParams] = useSearchParams()
  const inLibrary = Boolean(useMatch(item.to))
  const [open, setOpen] = useState(true)

  const entries = getLibraryEntries(lists?.lists ?? [])
  // Before the lists are known, a list of the URL is not taken for one that does not exist.
  const activeKnown = lists || !searchParams.has('list')
  const activeEntry = inLibrary && activeKnown ? findActiveEntry(entries, searchParams) : null
  const active = inLibrary && !open

  return (
    <div className="space-y-1">
      <div
        className={`flex items-center rounded-xl text-sm font-medium transition-colors ${getMenuItemColors(active)}`}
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

      <div id={ENTRIES_ID} hidden={!open} className="ml-5.5 border-l border-border pl-3">
        <ul className="space-y-0.5">
          {entries.map((entry, index) => (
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
          className="mt-0.5 block w-full cursor-pointer rounded-[10px] border border-transparent px-2.5 py-1.5 text-left text-[13px] font-medium text-text transition-colors hover:bg-surface-elevated"
        >
          + Nova lista
        </button>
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
