import { BrowserRouter, Route, Routes } from 'react-router-dom'

function HomePlaceholder() {
  return (
    <main className="min-h-screen flex items-center justify-center bg-slate-950 text-slate-100 p-6">
      <div className="max-w-md w-full rounded-xl border border-slate-800 bg-slate-900 p-8 text-center shadow-sm">
        <h1 className="text-2xl font-semibold tracking-tight">MoDb Portal</h1>
        <p className="mt-3 text-sm text-slate-400">
          Device linking, account sync, and backoffice tools will live here.
        </p>
      </div>
    </main>
  )
}

export default function App() {
  return (
    <BrowserRouter basename={import.meta.env.BASE_URL}>
      <Routes>
        <Route path="/" element={<HomePlaceholder />} />
        <Route path="*" element={<HomePlaceholder />} />
      </Routes>
    </BrowserRouter>
  )
}
