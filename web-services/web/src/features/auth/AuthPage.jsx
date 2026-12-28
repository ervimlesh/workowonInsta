import { useState } from 'react';
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom';
import { ArrowRight, Globe2 } from 'lucide-react';
import { api } from '../../lib/api';
import { useSession } from '../../state/session';

const AUTH_ENDPOINT = '/api/v1/identity-profile/auth';

export default function AuthPage({ mode }) {
  const isRegister = mode === 'register';
  const [displayName, setDisplayName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [error, setError] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const authenticated = useSession((state) => state.authenticated);
  const setSession = useSession((state) => state.setSession);
  const location = useLocation();
  const navigate = useNavigate();

  if (authenticated) return <Navigate to="/" replace />;

  const handleSubmit = async (event) => {
    event.preventDefault();
    setError('');

    if (isRegister && password !== confirmPassword) {
      setError('Passwords do not match.');
      return;
    }

    setSubmitting(true);
    try {
      const request = isRegister ? { displayName, email, password } : { email, password };
      const { data } = await api.post(`${AUTH_ENDPOINT}/${mode}`, request);
      setSession(data.user, data.accessToken);
      navigate(location.state?.from ?? '/', { replace: true });
    } catch (requestError) {
      setError(
        requestError.response?.data?.detail
          ?? requestError.response?.data?.message
          ?? 'Unable to connect. Please try again.',
      );
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <main className="auth-page">
      <div className="auth-layout">
        <section className="auth-card" aria-labelledby="auth-title">
          <Link className="auth-brand" to="/" aria-label="workowonInsta home">
            <span className="auth-brand-mark"><Globe2 size={21} /></span>
            <span>workowonInsta</span>
          </Link>
          <p className="auth-eyebrow">{isRegister ? 'Join your community' : 'Welcome back'}</p>
          <h1 id="auth-title">{isRegister ? 'Create your account' : 'Sign in to workowonInsta'}</h1>
          <p className="auth-subtitle">
            {isRegister
              ? 'Connect with people and communities across India.'
              : 'Pick up where you left off with your community.'}
          </p>

          <form className="auth-form" onSubmit={handleSubmit}>
            {isRegister && (
              <>
                <label htmlFor="display-name">Name</label>
                <input
                  id="display-name"
                  name="displayName"
                  type="text"
                  autoComplete="name"
                  value={displayName}
                  onChange={(event) => setDisplayName(event.target.value)}
                  maxLength={50}
                  required
                />
              </>
            )}

            <label htmlFor="email">Email address</label>
            <input
              id="email"
              name="email"
              type="email"
              autoComplete="email"
              value={email}
              onChange={(event) => setEmail(event.target.value)}
              maxLength={254}
              required
            />

            <div className="auth-password-label">
              <label htmlFor="password">Password</label>
              {isRegister && <span>At least 8 characters</span>}
            </div>
            <input
              id="password"
              name="password"
              type="password"
              autoComplete={isRegister ? 'new-password' : 'current-password'}
              value={password}
              onChange={(event) => setPassword(event.target.value)}
              minLength={isRegister ? 8 : undefined}
              maxLength={128}
              required
            />

            {isRegister && (
              <>
                <label htmlFor="confirm-password">Confirm password</label>
                <input
                  id="confirm-password"
                  name="confirm-password"
                  type="password"
                  autoComplete="new-password"
                  value={confirmPassword}
                  onChange={(event) => setConfirmPassword(event.target.value)}
                  minLength={8}
                  maxLength={128}
                  required
                />
              </>
            )}

            {error && <p className="auth-error" role="alert">{error}</p>}
            <button className="auth-submit" type="submit" disabled={submitting}>
              <span>{submitting ? 'Please wait…' : isRegister ? 'Create account' : 'Sign in'}</span>
              {!submitting && <ArrowRight size={18} />}
            </button>
          </form>
        </section>
        <p className="auth-switch">
          {isRegister ? 'Already have an account?' : 'New to workowonInsta?'}
          {' '}
          <Link to={isRegister ? '/login' : '/register'}>
            {isRegister ? 'Sign in' : 'Create an account'}
          </Link>
        </p>
      </div>
    </main>
  );
}
