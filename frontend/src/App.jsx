import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom'
import AdminLayout from './components/admin/AdminLayout.jsx'
import AdminRoute from './components/admin/AdminRoute.jsx'
import { AuthProvider } from './context/AuthContext.jsx'
import AdminDashboardPage from './pages/admin/AdminDashboardPage.jsx'
import AdminEventsPage from './pages/admin/AdminEventsPage.jsx'
import AdminInstallDetailPage from './pages/admin/AdminInstallDetailPage.jsx'
import AdminInstallsPage from './pages/admin/AdminInstallsPage.jsx'
import AdminUsersPage from './pages/admin/AdminUsersPage.jsx'
import AuthCallbackPage from './pages/AuthCallbackPage.jsx'
import AuthPage from './pages/AuthPage.jsx'
import HomePage from './pages/HomePage.jsx'
import LinkTvPage from './pages/LinkTvPage.jsx'

export default function App() {
  return (
    <BrowserRouter basename="/portal">
      <AuthProvider>
        <Routes>
          <Route path="/" element={<HomePage />} />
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
              <Route path="*" element={<Navigate to="/admin" replace />} />
            </Route>
          </Route>
          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </AuthProvider>
    </BrowserRouter>
  )
}
