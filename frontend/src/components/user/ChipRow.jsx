import { useEffect, useRef } from 'react'

/** Chips in one row, which scrolls sideways when they do not fit. The one of `activeKey` starts in the middle. */
export default function ChipRow({ label, activeKey, children }) {
  const rowRef = useRef(null)

  useEffect(() => {
    // Not scrollIntoView, which also moves the page.
    const row = rowRef.current
    const chip = row.querySelector('[aria-current="page"]')
    row.scrollLeft = chip.offsetLeft - (row.clientWidth - chip.offsetWidth) / 2
  }, [activeKey])

  return (
    <nav aria-label={label}>
      <div ref={rowRef} className="relative -mx-1 flex gap-2 overflow-x-auto p-1 pb-2 [scrollbar-width:thin]">
        {children}
      </div>
    </nav>
  )
}
