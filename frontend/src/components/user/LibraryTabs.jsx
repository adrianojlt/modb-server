import { useEffect, useRef } from 'react'
import { Link } from 'react-router-dom'

const CHIP_CLASSES =
  'shrink-0 cursor-pointer whitespace-nowrap rounded-full border px-4 py-2 text-sm font-medium transition-colors'

/** The lists of the library as chips, which scroll sideways when they do not fit. */
export default function LibraryTabs({ tabs, activeTab, onCreateList }) {
  const rowRef = useRef(null)
  const activePath = activeTab.path

  useEffect(() => {
    // Not scrollIntoView, which also moves the page.
    const row = rowRef.current
    const chip = row.querySelector('[aria-current="page"]')
    row.scrollLeft = chip.offsetLeft - (row.clientWidth - chip.offsetWidth) / 2
  }, [activePath])

  return (
    <nav aria-label="Listas da biblioteca">
      <div ref={rowRef} className="relative -mx-1 flex gap-2 overflow-x-auto p-1 pb-2 [scrollbar-width:thin]">
        {tabs.map((tab, index) => (
          <Link
            key={`${index}-${tab.path}`}
            to={tab.path}
            aria-current={tab === activeTab ? 'page' : undefined}
            className={`${CHIP_CLASSES} ${
              tab === activeTab
                ? 'border-accent bg-accent text-on-accent'
                : 'border-border bg-surface text-text-muted hover:border-border-strong hover:text-text'
            }`}
          >
            {tab.label}
          </Link>
        ))}
        <button
          type="button"
          aria-haspopup="dialog"
          onClick={onCreateList}
          className={`${CHIP_CLASSES} border-dashed border-border-strong bg-canvas text-text hover:border-text-muted`}
        >
          + Nova lista
        </button>
      </div>
    </nav>
  )
}
