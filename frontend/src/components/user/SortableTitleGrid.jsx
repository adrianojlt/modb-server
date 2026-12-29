import { useEffect, useRef } from 'react'
import {
  closestCenter,
  DndContext,
  KeyboardSensor,
  PointerSensor,
  useSensor,
  useSensors,
} from '@dnd-kit/core'
import {
  arrayMove,
  rectSortingStrategy,
  SortableContext,
  sortableKeyboardCoordinates,
} from '@dnd-kit/sortable'
import { formatTitleName } from '../../utils/titles.js'
import SortableTitleCard from './SortableTitleCard.jsx'
import TitleGrid from './TitleGrid.jsx'

const SCREEN_READER_INSTRUCTIONS = {
  draggable:
    'Para mover o título, carrega em Espaço. Depois escolhe a posição com as setas, e carrega em Espaço para o largar ou em Escape para cancelar.',
}

/** What screen readers hear during a drag. */
function getAnnouncements(items) {
  const getName = (id) => {
    const item = items.find((title) => title.id === id)
    return item ? formatTitleName(item) : 'O título'
  }
  const getPosition = (id) =>
    `posição ${items.findIndex((title) => title.id === id) + 1} de ${items.length}`
  // The first move comes right after the start, over the title itself, and replaces what was said.
  const describeMove = ({ active, over }) =>
    `A mover ${getName(active.id)}: ${getPosition((over ?? active).id)}.`

  return {
    onDragStart: describeMove,
    onDragOver: describeMove,
    onDragEnd: ({ active, over }) =>
      `${getName(active.id)} ficou na ${getPosition((over ?? active).id)}.`,
    onDragCancel: ({ active }) =>
      `Movimento cancelado. ${getName(active.id)} ficou na ${getPosition(active.id)}.`,
  }
}

/** A `TitleGrid` whose titles can be moved. `onOrder` gets the IDs of all of them, only when the order changes. */
export default function SortableTitleGrid({ items, library, onOrder, onPlay }) {
  const draggingRef = useRef(false)
  const sensors = useSensors(
    useSensor(PointerSensor),
    useSensor(KeyboardSensor, { coordinateGetter: sortableKeyboardCoordinates }),
  )
  const ids = items.map((item) => item.id)

  useEffect(
    () => () => {
      // The sensors listen on the document and outlive the grid: a later key would drop the title in a list not shown.
      if (draggingRef.current) {
        document.dispatchEvent(new KeyboardEvent('keydown', { code: 'Escape' }))
      }
    },
    [],
  )

  const handleDragEnd = ({ active, over }) => {
    draggingRef.current = false

    const from = ids.indexOf(active.id)
    const to = ids.indexOf(over?.id)

    // A title can leave the list while it is being moved.
    if (from !== -1 && to !== -1 && from !== to) {
      onOrder(arrayMove(ids, from, to))
    }
  }

  return (
    <DndContext
      sensors={sensors}
      collisionDetection={closestCenter}
      onDragStart={() => {
        draggingRef.current = true
      }}
      onDragEnd={handleDragEnd}
      onDragCancel={() => {
        draggingRef.current = false
      }}
      accessibility={{
        announcements: getAnnouncements(items),
        screenReaderInstructions: SCREEN_READER_INSTRUCTIONS,
      }}
    >
      <SortableContext items={ids} strategy={rectSortingStrategy} disabled={library.savingOrder}>
        <TitleGrid
          items={items}
          library={library}
          CardComponent={SortableTitleCard}
          onPlay={onPlay}
        />
      </SortableContext>
    </DndContext>
  )
}
