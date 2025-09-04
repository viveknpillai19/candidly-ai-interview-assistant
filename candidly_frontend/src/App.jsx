import { useEffect, useState } from 'react'

const API_BASE = import.meta.env.VITE_API_BASE || 'http://localhost:8080'

export default function App() {
  const [health, setHealth] = useState('checking…')

  useEffect(() => {
    fetch(`${API_BASE}/actuator/health`).then(async r => {
      setHealth(`${r.status} ${r.statusText}`)
    }).catch(() => setHealth('offline'))
  }, [])

  return (
    <div style={{fontFamily:'system-ui, sans-serif', padding: 24}}>
      <h1>Candidly AI – Dashboard</h1>
      <p>Backend health: <b>{health}</b></p>
      <p>API Base: <code>{API_BASE}</code></p>
    </div>
  )
}
