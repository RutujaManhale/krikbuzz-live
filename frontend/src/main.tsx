import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { motion } from 'framer-motion';
import { StrictMode, useState } from 'react';
import { createRoot } from 'react-dom/client';
import { BrowserRouter, Link, NavLink, Route, Routes, useLocation } from 'react-router-dom';
import './index.css';
import AuthPage from './pages/AuthPage';
import Landing from './pages/Landing';
import MatchCentre from './pages/MatchCentre';
import { Confirm, Providers, useAuth } from './ui';

function Layout() {
  const { session, signOut } = useAuth();
  const [leaving, setLeaving] = useState(false);
  const { pathname } = useLocation();
  return (
    <div className="mx-auto max-w-6xl px-4 pb-24">
      <header className="flex flex-wrap items-center justify-between gap-3 py-4">
        <Link to="/" className="font-display text-2xl font-extrabold uppercase italic">
          Krikbuzz<span className="text-lime">.</span>
        </Link>
        <nav aria-label="Main" className="flex items-center gap-3 text-sm">
          <NavLink to="/match" className={({ isActive }) => (isActive ? 'text-lime' : '')}>Match centre</NavLink>
          {session ? (
            <>
              <span className="flex items-center gap-2">
                <span aria-hidden className="grid size-8 place-items-center rounded-full bg-lime font-bold text-ink">
                  {session.user.name[0]?.toUpperCase()}
                </span>
                <span className="hidden sm:inline">{session.user.name}</span>
              </span>
              <button className="btn-ghost" onClick={() => setLeaving(true)}>Log out</button>
            </>
          ) : <Link className="btn" to="/login">Sign in</Link>}
        </nav>
      </header>
      <Confirm open={leaving} title="Log out of KRIKBUZZ?" onNo={() => setLeaving(false)}
        onYes={() => { signOut(); setLeaving(false); }} />
      <motion.main key={pathname} initial={{ opacity: 0 }} animate={{ opacity: 1 }}>
        <Routes>
          <Route path="/" element={<Landing />} />
          <Route path="/match" element={<MatchCentre />} />
          <Route path="/login" element={<AuthPage mode="login" />} />
          <Route path="/signup" element={<AuthPage mode="signup" />} />
          <Route path="*" element={<p>Page not found. <Link className="text-lime" to="/">Go home</Link></p>} />
        </Routes>
      </motion.main>
    </div>
  );
}

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <QueryClientProvider client={new QueryClient()}>
      <BrowserRouter>
        <Providers><Layout /></Providers>
      </BrowserRouter>
    </QueryClientProvider>
  </StrictMode>,
);
