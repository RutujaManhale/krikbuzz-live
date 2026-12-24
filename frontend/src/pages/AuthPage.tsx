import { useMutation } from '@tanstack/react-query';
import { Eye, EyeOff } from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import type { Session } from '../api';
import { api, useAuth, useToast } from '../ui';

export function strength(password: string) {
  return [password.length >= 8, password.length >= 12, /[a-z]/.test(password) && /[A-Z]/.test(password),
    /\d/.test(password) && /[^A-Za-z0-9]/.test(password)].filter(Boolean).length;
}

export default function AuthPage({ mode }: { mode: 'login' | 'signup' }) {
  const [form, setForm] = useState({ name: '', email: '', password: '' });
  const [show, setShow] = useState(false);
  const { signIn } = useAuth();
  const toast = useToast();
  const navigate = useNavigate();
  const signup = mode === 'signup';
  const submit = useMutation({
    mutationFn: () => api<Session>(`/auth/${mode}`,
      signup ? form : { email: form.email, password: form.password }),
    onSuccess: (session) => { signIn(session); toast(`Welcome, ${session.user.name}`); navigate('/match'); },
  });
  const onSubmit = (e: FormEvent) => { e.preventDefault(); submit.mutate(); };
  const bind = (key: keyof typeof form) => ({
    id: key, className: 'field', required: true, value: form[key],
    onChange: (e: { target: { value: string } }) => setForm({ ...form, [key]: e.target.value }),
  });
  const score = strength(form.password);

  return (
    <form onSubmit={onSubmit} className="card mx-auto max-w-md space-y-4">
      <h1 className="font-display text-4xl font-bold uppercase">{signup ? 'Join the stands' : 'Welcome back'}</h1>
      {signup && <label className="block">Name<input {...bind('name')} maxLength={60} autoComplete="name" /></label>}
      <label className="block">Email<input {...bind('email')} type="email" autoComplete="email" /></label>
      <div>
        <label htmlFor="password">Password</label>
        <div className="flex gap-2">
          <input {...bind('password')} type={show ? 'text' : 'password'} minLength={signup ? 8 : undefined}
            maxLength={72} autoComplete={signup ? 'new-password' : 'current-password'} />
          <button type="button" className="btn-ghost" onClick={() => setShow(!show)}
            aria-label={show ? 'Hide password' : 'Show password'}>
            {show ? <EyeOff size={18} /> : <Eye size={18} />}
          </button>
        </div>
        {signup && (
          <div className="mt-2">
            <meter className="w-full" min={0} max={4} low={2} high={3} optimum={4} value={score} aria-label="Password strength" />
            <p className="text-xs text-muted">{['Too short', 'Weak', 'Fair', 'Good', 'Strong'][score]}. Use 12+ characters.</p>
          </div>
        )}
      </div>
      {submit.isError && <p role="alert" className="text-danger">{submit.error.message}</p>}
      <button className="btn w-full" disabled={submit.isPending}>
        {submit.isPending ? 'Please wait…' : signup ? 'Create account' : 'Sign in'}
      </button>
      <p className="text-sm text-muted">
        {signup ? 'Already registered? ' : 'New here? '}
        <Link className="text-lime underline" to={signup ? '/login' : '/signup'}>{signup ? 'Sign in' : 'Create an account'}</Link>
      </p>
    </form>
  );
}
