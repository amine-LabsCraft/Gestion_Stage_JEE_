import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { BrowserRouter } from 'react-router-dom';
import { App } from './App';
import { capturePasswordLink } from './features/auth/passwordLink';
import { Assistant } from './features/assistant/Assistant';
import { AnnounceProvider } from './session/announce';
import { SessionProvider } from './session/session';
import '@fontsource-variable/dm-sans';
import './styles.css';
import './features/auth/login.css';

capturePasswordLink();
createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <BrowserRouter>
      <SessionProvider>
        <AnnounceProvider>
          <App />
          <Assistant />
        </AnnounceProvider>
      </SessionProvider>
    </BrowserRouter>
  </StrictMode>,
);
