import { Link, useLocation } from 'react-router-dom'
import { getDepartmentLabel } from '../../utils/titles.js'
import Poster from './Poster.jsx'

/** A person in the search results. The page of the person gets the search, to be able to go back to it. */
export default function PersonCard({ person }) {
  const { search } = useLocation()

  return (
    <li className="min-w-0">
      <Link
        to={`/person/${person.tmdbId}`}
        state={{ search, name: person.title }}
        className="group block rounded-lg"
      >
        <Poster title={person.title} poster={person.poster} />
        <h2 className="mt-2 line-clamp-2 break-words text-sm font-semibold text-text group-hover:underline">
          {person.title}
        </h2>
        <p className="mt-0.5 truncate text-xs text-text-muted">
          {getDepartmentLabel(person.department)}
        </p>
      </Link>
    </li>
  )
}
