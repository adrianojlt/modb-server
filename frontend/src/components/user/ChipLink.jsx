import { Link } from 'react-router-dom'

export const CHIP_CLASSES =
  'shrink-0 cursor-pointer whitespace-nowrap rounded-full border px-4 py-2 text-sm font-medium transition-colors'

/** One of the choices of a page, as a link, because the choice is in the URL. */
export default function ChipLink({ active, ...linkProps }) {
  return (
    <Link
      {...linkProps}
      aria-current={active ? 'page' : undefined}
      className={`${CHIP_CLASSES} ${
        active
          ? 'border-accent bg-accent text-on-accent'
          : 'border-border bg-surface text-text-muted hover:border-border-strong hover:text-text'
      }`}
    />
  )
}
