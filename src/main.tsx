import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import '@fontsource/kurale/cyrillic-400.css'
import '@fontsource/kurale/latin-400.css'
import '@fontsource/pt-serif/cyrillic-400.css'
import '@fontsource/pt-serif/cyrillic-700.css'
import '@fontsource/pt-serif/latin-400.css'
import '@fontsource/pt-serif/latin-700.css'
import '@fontsource/marck-script/cyrillic-400.css'
import '@fontsource/marck-script/latin-400.css'
import '@fontsource/bad-script/cyrillic-400.css'
import '@fontsource/bad-script/latin-400.css'
import './index.css'
import App from './App.tsx'
import { setupPwaUpdate } from './pwaUpdate'

setupPwaUpdate()

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <App />
  </StrictMode>,
)
