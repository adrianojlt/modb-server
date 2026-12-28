import { useAuth } from '../../context/AuthContext.jsx'
import { ListsProvider } from '../../context/ListsContext.jsx'
import { useTvAccess } from '../../hooks/useTvAccess.js'
import SideMenuLayout from '../SideMenuLayout.jsx'
import LibraryMenu from './LibraryMenu.jsx'

const NAV_ITEMS = [
  {
    to: '/library',
    label: 'Biblioteca',
    SidebarItem: LibraryMenu,
    icon: (
      <svg className="h-4 w-4 shrink-0" viewBox="0 0 24 24" fill="none" aria-hidden="true">
        <path
          d="M4 4v16M9 4v16M14 4.5l5 15"
          stroke="currentColor"
          strokeWidth="2"
          strokeLinecap="round"
        />
      </svg>
    ),
  },
  {
    to: '/search',
    label: 'Pesquisar',
    icon: (
      <svg className="h-4 w-4 shrink-0" viewBox="0 0 24 24" fill="none" aria-hidden="true">
        <circle cx="11" cy="11" r="7" stroke="currentColor" strokeWidth="2" />
        <path d="M20 20l-4-4" stroke="currentColor" strokeWidth="2" strokeLinecap="round" />
      </svg>
    ),
  },
  {
    to: '/tv',
    label: 'TV',
    tvOnly: true,
    icon: (
      <svg className="h-4 w-4 shrink-0" viewBox="0 0 24 24" fill="none" aria-hidden="true">
        <rect x="3" y="5" width="18" height="14" rx="2" stroke="currentColor" strokeWidth="2" />
        <path d="M10 9l5 3-5 3z" stroke="currentColor" strokeWidth="2" strokeLinejoin="round" />
      </svg>
    ),
  },
  {
    to: '/admin',
    label: 'Administração',
    adminOnly: true,
    icon: (
      <svg className="h-4 w-4 shrink-0" viewBox="0 0 24 24" fill="none" aria-hidden="true">
        <rect x="3" y="3" width="7" height="7" rx="1.5" stroke="currentColor" strokeWidth="2" />
        <rect x="14" y="3" width="7" height="7" rx="1.5" stroke="currentColor" strokeWidth="2" />
        <rect x="3" y="14" width="7" height="7" rx="1.5" stroke="currentColor" strokeWidth="2" />
        <rect x="14" y="14" width="7" height="7" rx="1.5" stroke="currentColor" strokeWidth="2" />
      </svg>
    ),
  },
]

export default function UserLayout() {
  const { isAdmin } = useAuth()
  const hasTvAccess = useTvAccess()
  const navItems = NAV_ITEMS.filter(
    (item) => (hasTvAccess || !item.tvOnly) && (isAdmin || !item.adminOnly),
  )

  return (
    <ListsProvider>
      <SideMenuLayout brandTo="/" navItems={navItems} navLabel="Navegação da área pessoal" />
    </ListsProvider>
  )
}
