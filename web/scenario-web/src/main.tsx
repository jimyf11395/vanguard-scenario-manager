import React from 'react'
import ReactDOM from 'react-dom/client'
import { BrowserRouter } from 'react-router-dom'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { iniciarSesion } from './lib/auth'
import App from './App'
import './index.css'

const cliente = new QueryClient({ defaultOptions: { queries: { staleTime: 15_000, retry: 1, refetchOnWindowFocus: false } } })

iniciarSesion()
  .then(() => {
    ReactDOM.createRoot(document.getElementById('root')!).render(
      <React.StrictMode>
        <QueryClientProvider client={cliente}>
          <BrowserRouter>
            <App />
          </BrowserRouter>
        </QueryClientProvider>
      </React.StrictMode>,
    )
  })
  .catch((e) => {
    document.getElementById('root')!.innerHTML =
      `<div style="padding:32px;font-family:system-ui">No se pudo iniciar sesión con Keycloak: ${String(e)}. Revisa que el contenedor keycloak esté arriba.</div>`
  })
