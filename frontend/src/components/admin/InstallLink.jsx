import { Link } from 'react-router-dom'
import { getInstallPath, truncateId } from '../../utils/adminFormat.js'

export default function InstallLink({ installId, name, className = '' }) {
  return (
    <Link
      to={getInstallPath(installId)}
      title={installId}
      // Rows that contain this link have their own click action.
      onClick={(event) => event.stopPropagation()}
      className={`font-medium text-text hover:text-accent hover:underline ${
        name ? '' : 'font-mono'
      } ${className}`}
    >
      {name || truncateId(installId)}
    </Link>
  )
}
