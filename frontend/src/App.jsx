import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom'
import { AuthProvider } from './context/AuthContext.jsx'
import AdminPlaceholderPage from './pages/AdminPlaceholderPage.jsx'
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
          <Route path="/admin/*" element={<AdminPlaceholderPage />} />
          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </AuthProvider>
    </BrowserRouter>
  )
}
