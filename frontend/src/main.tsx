import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { BrowserRouter } from 'react-router-dom';
import { App } from './App';
import { AnnounceProvider } from './session/announce';
import { SessionProvider } from './session/session';
import './styles.css';

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <BrowserRouter>
      <SessionProvider>
        <AnnounceProvider>
          <App />
        </AnnounceProvider>
      </SessionProvider>
    </BrowserRouter>
  </StrictMode>,
);
