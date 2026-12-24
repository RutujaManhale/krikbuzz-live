import { createContext, useCallback, useContext, useEffect, useRef, useState, type ReactNode } from 'react';
import { AnimatePresence, motion } from 'framer-motion';
import { api, loadSession, saveSession, type Session } from './api';

// ---- auth ----
type Auth = { session: Session | null; signIn: (s: Session) => void; signOut: () => void };
const AuthContext = createContext<Auth>({ session: null, signIn: () => {}, signOut: () => {} });
export const useAuth = () => useContext(AuthContext);

// ---- toasts ----
type Toast = { id: number; text: string; bad: boolean };
const ToastContext = createContext<(text: string, bad?: boolean) => void>(() => {});
export const useToast = () => useContext(ToastContext);

export function Providers({ children }: { children: ReactNode }) {
  const [session, setSession] = useState<Session | null>(loadSession);
  const [toasts, setToasts] = useState<Toast[]>([]);
  const signIn = (s: Session) => { saveSession(s); setSession(s); };
  const signOut = () => { saveSession(null); setSession(null); };

  useEffect(() => {
    const onExpired = () => setSession(null);
    window.addEventListener('signed-out', onExpired);
    return () => window.removeEventListener('signed-out', onExpired);
  }, []);

  const toast = useCallback((text: string, bad = false) => {
    const id = Date.now() + Math.random();
    setToasts((list) => [...list, { id, text, bad }]);
    setTimeout(() => setToasts((list) => list.filter((t) => t.id !== id)), 4000);
  }, []);

  return (
    <AuthContext.Provider value={{ session, signIn, signOut }}>
      <ToastContext.Provider value={toast}>
        {children}
        <div role="status" aria-live="polite" className="fixed inset-x-4 bottom-4 z-50 space-y-2 sm:left-auto sm:w-80">
          <AnimatePresence>
            {toasts.map((t) => (
              <motion.div key={t.id} initial={{ opacity: 0, y: 12 }} animate={{ opacity: 1, y: 0 }} exit={{ opacity: 0 }}
                className={`rounded-xl border p-3 text-sm shadow-lg bg-panel ${t.bad ? 'border-danger' : 'border-lime'}`}>
                {t.text}
              </motion.div>
            ))}
          </AnimatePresence>
        </div>
      </ToastContext.Provider>
    </AuthContext.Provider>
  );
}

export function Skeleton({ rows = 3 }: { rows?: number }) {
  return (
    <div aria-label="Loading" className="space-y-3">
      {Array.from({ length: rows }, (_, i) => <div key={i} className="h-12 animate-pulse rounded-xl bg-white/5" />)}
    </div>
  );
}

export const Empty = ({ children }: { children: ReactNode }) => (
  <p className="rounded-xl border border-dashed border-white/15 p-8 text-center text-muted">{children}</p>
);

export function ErrorBox({ message, onRetry }: { message: string; onRetry: () => void }) {
  return (
    <div role="alert" className="rounded-xl border border-danger/60 p-6 text-center">
      <p className="mb-3">{message}</p>
      <button className="btn-ghost" onClick={onRetry}>Try again</button>
    </div>
  );
}

/** Native <dialog>: focus trapping and Escape work without extra code. */
export function Confirm({ open, title, onYes, onNo }:
  { open: boolean; title: string; onYes: () => void; onNo: () => void }) {
  const ref = useRef<HTMLDialogElement>(null);
  useEffect(() => {
    if (open) ref.current?.showModal?.();
    else ref.current?.close?.();
  }, [open]);
  return (
    <dialog ref={ref} onCancel={onNo} aria-label={title}
      className="m-auto w-80 rounded-2xl border border-white/15 bg-panel p-6 text-white backdrop:bg-black/70">
      <p className="mb-4 font-semibold">{title}</p>
      <div className="flex justify-end gap-2">
        <button className="btn-ghost" onClick={onNo}>Cancel</button>
        <button className="btn" onClick={onYes}>Confirm</button>
      </div>
    </dialog>
  );
}

export { api };
