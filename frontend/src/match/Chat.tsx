import { useMutation } from '@tanstack/react-query';
import { motion } from 'framer-motion';
import { Send } from 'lucide-react';
import { useEffect, useRef, useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import type { ChatMessage } from '../useLiveMatch';
import { api, Empty, useAuth, useToast } from '../ui';

export default function Chat({ matchId, messages, onSent }:
  { matchId: string; messages: ChatMessage[]; onSent: (m: ChatMessage) => void }) {
  const { session } = useAuth();
  const toast = useToast();
  const [text, setText] = useState('');
  const box = useRef<HTMLUListElement>(null);
  useEffect(() => { if (box.current) box.current.scrollTop = box.current.scrollHeight; }, [messages.length]);

  const send = useMutation({
    mutationFn: (value: string) => api<ChatMessage>(`/matches/${matchId}/chat`, { text: value }),
    onSuccess: (message) => { onSent(message); setText(''); },
    onError: (e) => toast(e.message, true), // the text stays, so the fan can retry
  });
  const submit = (e: FormEvent) => {
    e.preventDefault();
    if (text.trim() && !send.isPending) send.mutate(text.trim());
  };

  return (
    <div>
      {messages.length === 0 ? <Empty>The stands are quiet. Say something about the match.</Empty> : (
        <ul ref={box} className="max-h-96 space-y-2 overflow-y-auto" aria-live="polite" tabIndex={0}>
          {messages.map((m) => (
            <motion.li key={m.id} initial={{ opacity: 0, y: 8 }} animate={{ opacity: 1, y: 0 }} className="flex gap-2">
              <span aria-hidden className="grid size-8 shrink-0 place-items-center rounded-full bg-white/10 text-sm font-bold">
                {m.name[0]?.toUpperCase()}
              </span>
              <div>
                <p className="text-xs text-muted">{m.name} · {new Date(m.createdAt).toLocaleTimeString()}</p>
                {/* React escapes text, so chat can never inject HTML. */}
                <p className="break-all">{m.text}</p>
              </div>
            </motion.li>
          ))}
        </ul>
      )}
      {session ? (
        <form onSubmit={submit} className="mt-3 flex gap-2">
          <input className="field" aria-label="Chat message" maxLength={280} value={text}
            onChange={(e) => setText(e.target.value)} placeholder="Cheer for your side" />
          <button className="btn" disabled={!text.trim() || send.isPending} aria-label="Send">
            {send.isPending ? 'Checking…' : <Send size={18} />}
          </button>
        </form>
      ) : <p className="mt-3"><Link className="text-lime underline" to="/login">Sign in</Link> to chat.</p>}
      <p className="mt-1 text-xs text-muted">{text.length}/280 · messages are moderated</p>
    </div>
  );
}
