import PersonCard from './PersonCard.jsx'
import TitleCard from './TitleCard.jsx'
import { getTitleKey } from '../../utils/titles.js'

/** Posters of titles, each with its star and its button "Listas". A person of the search has neither. */
export default function TitleGrid({ items, library, CardComponent = TitleCard }) {
  return (
    <ul className="grid grid-cols-2 gap-x-3 gap-y-6 sm:grid-cols-3 sm:gap-x-4 md:grid-cols-4 xl:grid-cols-5">
      {items.map((item) =>
        item.type === 'person' ? (
          <PersonCard key={getTitleKey(item)} person={item} />
        ) : (
          <CardComponent
            key={getTitleKey(item)}
            item={item}
            favorite={library.isFavorite(item)}
            saving={library.isSaving(item)}
            onToggleFavorite={() => library.toggleFavorite(item)}
            onOpenLists={() => library.openLists(item)}
          />
        ),
      )}
    </ul>
  )
}
