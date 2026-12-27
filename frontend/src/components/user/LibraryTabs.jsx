import ChipLink, { CHIP_CLASSES } from './ChipLink.jsx'
import ChipRow from './ChipRow.jsx'

/** The lists of the library as chips. */
export default function LibraryTabs({ tabs, activeTab, onCreateList }) {
  return (
    <ChipRow label="Listas da biblioteca" activeKey={activeTab.path}>
      {tabs.map((tab, index) => (
        <ChipLink key={`${index}-${tab.path}`} to={tab.path} active={tab === activeTab}>
          {tab.label}
        </ChipLink>
      ))}
      <button
        type="button"
        aria-haspopup="dialog"
        onClick={onCreateList}
        className={`${CHIP_CLASSES} border-dashed border-border-strong bg-canvas text-text hover:border-text-muted`}
      >
        + Nova lista
      </button>
    </ChipRow>
  )
}
