import { useLayoutEffect, useRef, useState } from 'react'
import TitleGrid from './TitleGrid.jsx'

const PAGE_SIZE = 30

/** A long career has too many posters to load at once. */
export default function PagedTitleGrid({ items, library }) {
  const gridRef = useRef(null)
  const [shownCount, setShownCount] = useState(PAGE_SIZE)

  useLayoutEffect(() => {
    // The new titles push the button away, or take its place: the focus goes to the first of them.
    if (shownCount > PAGE_SIZE) {
      gridRef.current.querySelectorAll('h2')[shownCount - PAGE_SIZE].focus()
    }
  }, [shownCount])

  return (
    <div ref={gridRef} className="space-y-6">
      <TitleGrid items={items.slice(0, shownCount)} library={library} />

      {shownCount < items.length && (
        <div className="flex justify-center">
          <button
            type="button"
            onClick={() => setShownCount(shownCount + PAGE_SIZE)}
            className="cursor-pointer rounded-xl border border-border bg-surface px-5 py-2.5 text-sm font-semibold text-text transition-colors hover:border-border-strong"
          >
            Carregar mais
          </button>
        </div>
      )}
    </div>
  )
}
