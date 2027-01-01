import React from 'react';
import ReactDOM from 'react-dom/client';
import { BrowserRouter } from 'react-router-dom';
import { BillSafeProvider } from './lib/store';
import { installGlobalCrashHandlers } from './lib/crashReporter';
import { App } from './App';
import './index.css';
import './landing.css';

installGlobalCrashHandlers();

try {
  if (localStorage.getItem('billsafe_theme') === 'dark') {
    document.documentElement.dataset.theme = 'dark';
  }
} catch {
  // ignore storage errors
}

if ('serviceWorker' in navigator && import.meta.env.PROD) {
  window.addEventListener('load', () => {
    navigator.serviceWorker.register('/sw.js').catch(() => {});
  });
}

ReactDOM.createRoot(document.getElementById('root')!).render(
  <React.StrictMode>
    <BrowserRouter>
      <BillSafeProvider>
        <App />
      </BillSafeProvider>
    </BrowserRouter>
  </React.StrictMode>
);
