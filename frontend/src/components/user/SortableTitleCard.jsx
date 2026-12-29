import { useSortable } from '@dnd-kit/sortable'
import { CSS } from '@dnd-kit/utilities'
import TitleCard from './TitleCard.jsx'

/** A `TitleCard` of a `SortableTitleGrid`. Only its handle starts a drag, so that a swipe on the rest scrolls the page. */
export default function SortableTitleCard(props) {
  const {
    items,
    attributes,
    listeners,
    isDragging,
    setNodeRef,
    setActivatorNodeRef,
    transform,
    transition,
  } = useSortable({ id: props.item.id, attributes: { roleDescription: 'ordenável' } })

  const handleProps = { ref: setActivatorNodeRef, ...attributes, ...listeners }

  return (
    <TitleCard
      {...props}
      cardRef={setNodeRef}
      // Without the scale of the transform, as the cards can have different heights.
      style={{ transform: CSS.Translate.toString(transform), transition }}
      dragging={isDragging}
      handleProps={items.length > 1 ? handleProps : undefined}
    />
  )
}
