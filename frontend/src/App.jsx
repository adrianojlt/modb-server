import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom'
import AdminLayout from './components/admin/AdminLayout.jsx'
import AdminRoute from './components/admin/AdminRoute.jsx'
import TvRoute from './components/user/TvRoute.jsx'
import UserLayout from './components/user/UserLayout.jsx'
import UserRoute from './components/user/UserRoute.jsx'
import { AuthProvider } from './context/AuthContext.jsx'
import AdminDashboardPage from './pages/admin/AdminDashboardPage.jsx'
import AdminEventsPage from './pages/admin/AdminEventsPage.jsx'
import AdminInstallDetailPage from './pages/admin/AdminInstallDetailPage.jsx'
import AdminInstallsPage from './pages/admin/AdminInstallsPage.jsx'
import AdminRecommendationsPage from './pages/admin/AdminRecommendationsPage.jsx'
import AdminUsersPage from './pages/admin/AdminUsersPage.jsx'
import AuthCallbackPage from './pages/AuthCallbackPage.jsx'
import AuthPage from './pages/AuthPage.jsx'
import LibraryPage from './pages/LibraryPage.jsx'
import LinkTvPage from './pages/LinkTvPage.jsx'
import PersonPage from './pages/PersonPage.jsx'
import SearchPage from './pages/SearchPage.jsx'
import TvPage from './pages/TvPage.jsx'
import TvPlayerPage from './pages/TvPlayerPage.jsx'

export default function App() {
  return (
    <BrowserRouter basename="/portal">
      <AuthProvider>
        <Routes>
          <Route path="/" element={<UserRoute />}>
            <Route element={<UserLayout />}>
              <Route index element={<Navigate to="/library" replace />} />
              <Route path="library" element={<LibraryPage />} />
              {/* Someone can have saved the old address. */}
              <Route path="favorites" element={<Navigate to="/library" replace />} />
              <Route path="search" element={<SearchPage />} />
              <Route path="person/:tmdbId" element={<PersonPage />} />
              <Route element={<TvRoute />}>
                <Route path="tv" element={<TvPage />} />
              </Route>
            </Route>
            <Route element={<TvRoute />}>
              <Route path="tv/:id" element={<TvPlayerPage />} />
            </Route>
          </Route>
          <Route path="/login" element={<AuthPage mode="login" />} />
          <Route path="/register" element={<AuthPage mode="register" />} />
          <Route path="/auth/callback" element={<AuthCallbackPage />} />
          <Route path="/link" element={<LinkTvPage />} />
          <Route path="/admin" element={<AdminRoute />}>
            <Route element={<AdminLayout />}>
              <Route index element={<AdminDashboardPage />} />
              <Route path="events" element={<AdminEventsPage />} />
              <Route path="installs" element={<AdminInstallsPage />} />
              <Route path="installs/:installId" element={<AdminInstallDetailPage />} />
              <Route path="users" element={<AdminUsersPage />} />
              <Route path="recommendations" element={<AdminRecommendationsPage />} />
              <Route path="*" element={<Navigate to="/admin" replace />} />
            </Route>
          </Route>
          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </AuthProvider>
    </BrowserRouter>
  )
}
