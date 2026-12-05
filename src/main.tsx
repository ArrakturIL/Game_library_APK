import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import '@fontsource/yeseva-one/cyrillic-400.css'
import '@fontsource/yeseva-one/latin-400.css'
import '@fontsource/philosopher/cyrillic-400.css'
import '@fontsource/philosopher/cyrillic-700.css'
import '@fontsource/philosopher/latin-400.css'
import '@fontsource/philosopher/latin-700.css'
import './index.css'
import App from './App.tsx'
import { setupPwaUpdate } from './pwaUpdate'

setupPwaUpdate()

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <App />
  </StrictMode>,
)
