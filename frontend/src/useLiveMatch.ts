import { useQueryClient } from '@tanstack/react-query';
import { useCallback, useEffect, useState } from 'react';
import { API_URL, api } from './api';
import { addBall, type Ball, type Feed } from './feed';

export type Status = 'connecting' | 'live' | 'offline';
export type ChatMessage = { id: number; userId: string; name: string; text: string; createdAt: string };
type Snapshot = {
  lastSeq: number; paused: boolean; teams: [string, string]; balls: Ball[];
  open: { innings: number; over: number };
};

/** Loads a snapshot, then follows the WebSocket, resuming from the last seq after any drop. */
export function useLiveMatch(matchId: string) {
  const queries = useQueryClient();
  const [feed, setFeed] = useState<Feed>({ balls: [], lastSeq: 0 });
  const [snapshot, setSnapshot] = useState<Snapshot | null>(null);
  const [chat, setChat] = useState<ChatMessage[]>([]);
  const [status, setStatus] = useState<Status>('connecting');
  const [error, setError] = useState('');
  const [attempt, setAttempt] = useState(0);

  const addChat = useCallback((m: ChatMessage) => {
    setChat((list) => (list.some((x) => x.id === m.id) ? list : [...list, m].slice(-100)));
  }, []);

  useEffect(() => {
    let socket: WebSocket | undefined;
    let timer: ReturnType<typeof setTimeout>;
    let stopped = false;
    let delay = 500;
    let current: Feed = { balls: [], lastSeq: 0 };

    const loadChat = () =>
      api<{ messages: ChatMessage[] }>(`/matches/${matchId}/chat`)
        .then((r) => r.messages.forEach(addChat))
        .catch(() => {});

    async function resync() {
      const state = await api<Snapshot>(`/matches/${matchId}/state`);
      current = { balls: state.balls, lastSeq: state.lastSeq };
      setSnapshot(state);
      setFeed(current);
      setError('');
    }

    function connect() {
      if (stopped) return;
      const url = `${API_URL.replace(/^http/, 'ws')}/ws?matchId=${matchId}&since=${current.lastSeq}`;
      const ws = new WebSocket(url);
      socket = ws;
      ws.onopen = () => {
        delay = 500;
        setStatus('live');
        loadChat();
      };
      ws.onmessage = (event) => {
        const message = JSON.parse(event.data);
        if (message.type === 'ball') {
          const next = addBall(current, message);
          if (next === 'gap') {
            ws.onclose = null;
            ws.close();
            resync().then(connect).catch(retry);
            return;
          }
          if (next === current) return;
          current = next;
          setFeed(next);
          if (message.wicketType === null && message.legalBalls % 6 !== 0) return;
          queries.invalidateQueries({ queryKey: ['insights'] });
          // An over may have just finished, so scores may have changed.
          queries.invalidateQueries({ queryKey: ['leaderboard'] });
          queries.invalidateQueries({ queryKey: ['mine'] });
        } else if (message.type === 'commentary') {
          current = {
            ...current,
            balls: current.balls.map((b) => (b.seq === message.seq
              ? { ...b, commentary: message.commentary, commentarySource: message.commentarySource } : b)),
          };
          setFeed(current);
        } else if (message.type === 'chat') {
          addChat(message);
        }
      };
      ws.onclose = retry;
    }

    function retry() {
      if (stopped) return;
      setStatus('offline');
      timer = setTimeout(() => (current.lastSeq ? connect() : start()), delay);
      delay = Math.min(delay * 2, 8000);
    }

    function start() {
      resync().then(connect).catch((e: Error) => {
        setError(e.message);
        retry();
      });
    }

    setChat([]);
    setSnapshot(null);
    start();
    return () => {
      stopped = true;
      clearTimeout(timer);
      if (socket) {
        socket.onclose = null;
        socket.close();
      }
    };
  }, [matchId, attempt, addChat, queries]);

  return { feed, snapshot, chat, addChat, status, error, retry: () => setAttempt((a) => a + 1) };
}
