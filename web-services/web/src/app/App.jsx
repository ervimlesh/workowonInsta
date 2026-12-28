import { LogOut, Home, Search, Clapperboard, MessageCircle, UserRound, Users, Bell, PlusSquare, Globe2, Compass, Menu } from 'lucide-react';
import { NavLink, Navigate, Outlet, Route, Routes, useLocation, useNavigate } from 'react-router-dom';
import { useCallback, useEffect, useRef, useState } from 'react';
import AuthPage from '../features/auth/AuthPage';
import PlaceholderPage from '../components/layout/PlaceholderPage';
import SocialGraphPage from '../features/social-graph/SocialGraphPage';
import ProfilePage from '../features/profile/ProfilePage';
import HomePage from '../features/home/HomePage';
import MessagesPage from '../features/messages/MessagesPage';
import CreatePostPage from '../features/posts/CreatePostPage';
import { api, socialGraphApi } from '../lib/api';
import { profileName, visibleHandle } from '../lib/profile';
import { useSession } from '../state/session';

const links = [
  ['/', 'Home', Home],
  ['/search', 'Search', Search],
  ['/reels', 'Reels', Clapperboard],
  ['/messages', 'Messages', MessageCircle],
  ['/notifications', 'Notifications', Bell],
  ['/create', 'Create', PlusSquare],
  ['/communities', 'Communities', Users],
  ['/connections', 'Connections', Users],
  ['/profile/me', 'Profile', UserRound],
];

function RequireAuth() {
  const authenticated = useSession((state) => state.authenticated);
  const location = useLocation();

  return authenticated
    ? <Outlet />
    : <Navigate to="/login" replace state={{ from: location.pathname }} />;
}

function suggestionErrorMessage(error, service) {
  if (error.response?.status === 401) {
    return service === 'social-graph'
      ? 'Social graph rejected your session. Both backends must use the same JWT_SECRET; sign out and back in after fixing it.'
      : 'Your session has expired. Sign out and back in to load suggestions.';
  }
  return error.response?.data?.detail
    ?? error.response?.data?.message
    ?? `${service} is unavailable${error.response?.status ? ` (HTTP ${error.response.status})` : ''}.`;
}

function AppShell() {
  const user = useSession((state) => state.user);
  const authenticated = useSession((state) => state.authenticated);
  const setUser = useSession((state) => state.setUser);
  const clearSession = useSession((state) => state.clear);
  const [suggestions, setSuggestions] = useState([]);
  const [suggestionError, setSuggestionError] = useState('');
  const [busySuggestion, setBusySuggestion] = useState('');
  const [accountError, setAccountError] = useState('');
  const suggestionRequest = useRef(0);
  const [menuOpen, setMenuOpen] = useState(false);
  const navigate = useNavigate();

  const signOut = () => {
    clearSession();
    navigate('/login', { replace: true });
  };

  useEffect(() => {
    if (!authenticated || user) return;
    api.get('/api/v1/identity-profile/auth/me')
      .then(({ data }) => setUser(data))
      .catch((error) => {
        setAccountError(error.response?.data?.detail ?? 'Could not load your profile name.');
      });
  }, [authenticated, user, setUser]);

  const loadSuggestions = useCallback(async () => {
    const requestId = ++suggestionRequest.current;
    setSuggestionError('');
    let users;
    try {
      ({ data: users } = await api.get('/api/v1/identity-profile/user/discover?limit=100'));
    } catch (error) {
      if (requestId === suggestionRequest.current) {
        setSuggestions([]);
        setSuggestionError(suggestionErrorMessage(error, 'Identity profile'));
      }
      return;
    }
    if (users.length === 0) {
      if (requestId === suggestionRequest.current) setSuggestions([]);
      return;
    }

    const candidateIds = users.map(({ id }) => id).join(',');
    try {
      const { data: recommendations } = await socialGraphApi.get(
        `/api/v1/social-graph/me/suggestions?candidateIds=${encodeURIComponent(candidateIds)}`,
      );
      const usersById = new Map(users.map((person) => [person.id, person]));
      if (requestId === suggestionRequest.current) {
        setSuggestions(recommendations
          .map(({ userId, mutualFollowingCount }) => ({
            ...usersById.get(userId),
            mutualFollowingCount,
          }))
          .filter(({ id }) => id));
      }
    } catch (error) {
      if (requestId === suggestionRequest.current) {
        setSuggestions([]);
        setSuggestionError(suggestionErrorMessage(error, 'social-graph'));
      }
    }
  }, []);

  useEffect(() => {
    loadSuggestions();
    const refreshSuggestions = () => loadSuggestions();
    window.addEventListener('social-graph-updated', refreshSuggestions);
    return () => window.removeEventListener('social-graph-updated', refreshSuggestions);
  }, [loadSuggestions]);

  const followSuggestedPerson = async (person) => {
    setBusySuggestion(person.id);
    setSuggestionError('');
    try {
      await socialGraphApi.post(`/api/v1/social-graph/users/${person.id}/follow`);
      setSuggestions((current) => current.filter(({ id }) => id !== person.id));
      window.dispatchEvent(new Event('social-graph-updated'));
    } catch (error) {
      setSuggestionError(
        error.response?.data?.detail
          ?? error.response?.data?.message
          ?? 'Could not follow this account. Please try again.',
      );
    } finally {
      setBusySuggestion('');
    }
  };

  return (
    <div className="shell">
      <aside className="sidebar" aria-label="Application sidebar">
        <NavLink className="brand" to="/" aria-label="workowonInsta home">
          <span className="brand-mark"><Globe2 size={20} /></span>
          <span>workowonInsta</span>
        </NavLink>
        <nav aria-label="Main navigation">
          {links.map(([to, label, Icon]) => (
            <NavLink key={to} to={to} end={to === '/'}>
              <Icon size={20} />
              <span>{label}</span>
              {label === 'Notifications' && <i className="nav-notification-dot" />}
            </NavLink>
          ))}
        </nav>
        <div className="sidebar-account">
          <span className="account-email">{user?.email ?? 'Signed in'}</span>
          <button type="button" onClick={signOut} aria-label="Sign out">
            <LogOut size={18} />
            <span>Sign out</span>
          </button>
        </div>
        <button
          type="button"
          className="more-menu-button"
          aria-expanded={menuOpen}
          onClick={() => setMenuOpen((open) => !open)}
        >
          <Menu size={20} /><span>More</span>
        </button>
        {menuOpen && (
          <div className="more-menu">
            <button type="button" onClick={signOut}><LogOut size={17} /> Sign out</button>
            <span>Connect · Share · Belong</span>
          </div>
        )}
      </aside>
      <main className="main">
        <Outlet />
      </main>
      <aside className="right-rail" aria-label="People and communities">
        <div className="current-account">
          <span className="account-avatar">{profileName(user, true).slice(0, 1).toUpperCase()}</span>
          <span>
            <strong>{profileName(user, true)}</strong>
            <small>{visibleHandle(user?.handle) ? `@${user.handle}` : 'Complete your profile'}</small>
          </span>
          <NavLink to="/profile/me">View</NavLink>
        </div>
        {accountError && <p className="suggestion-error" role="alert">{accountError}</p>}
        <section className="suggested-people">
          <div className="rail-section-heading"><h2>Suggested for you</h2><NavLink to="/search"><Compass size={14} /> Explore</NavLink></div>
          {suggestionError && <p className="suggestion-error" role="alert">{suggestionError}</p>}
          {suggestions.map((person) => (
            <div className="suggested-person" key={person.id}>
              <NavLink className="suggested-person-profile" to={`/profile/${person.id}`}>
                <span className="suggested-avatar" aria-hidden="true">
                  {profileName(person).slice(0, 1).toUpperCase()}
                </span>
                <span>
                  <strong>{profileName(person)}</strong>
                  <small>
                    {person.mutualFollowingCount > 0
                      ? `Followed by ${person.mutualFollowingCount} in your circle`
                      : visibleHandle(person.handle) ? `@${person.handle}` : 'Profile name not set'}
                  </small>
                </span>
              </NavLink>
              <button
                type="button"
                disabled={busySuggestion === person.id}
                onClick={() => followSuggestedPerson(person)}
              >
                {busySuggestion === person.id ? 'Following…' : 'Follow'}
              </button>
            </div>
          ))}
          {!suggestionError && suggestions.length === 0 && (
            <p className="suggestion-empty">You’re all caught up. Check back as more people join.</p>
          )}
        </section>
        <section className="rail-communities">
          <div className="rail-section-heading"><h2>Communities nearby</h2><NavLink to="/communities">See all</NavLink></div>
          <NavLink className="community-chip" to="/communities"><span>✳</span><span><strong>Delhi Creators</strong><small>Meet your creative neighbours</small></span></NavLink>
          <NavLink className="community-chip" to="/communities"><span>⌘</span><span><strong>India Tech Circle</strong><small>Ideas, builders, and good work</small></span></NavLink>
        </section>
        <footer className="rail-footer">About · Help · Privacy · Terms<br />© 2026 workowonInsta</footer>
      </aside>
    </div>
  );
}

export default function App() {
  return (
    <Routes>
      <Route path="/login" element={<AuthPage mode="login" />} />
      <Route path="/register" element={<AuthPage mode="register" />} />
      <Route element={<RequireAuth />}>
        <Route element={<AppShell />}>
          <Route path="/" element={<HomePage />} />
          {links.slice(1).map(([to, label]) => (
            <Route
              key={to}
              path={to.slice(1)}
              element={
                to === '/connections'
                  ? <SocialGraphPage />
                  : to === '/profile/me'
                    ? <ProfilePage />
                    : to === '/messages'
                      ? <MessagesPage />
                      : to === '/create'
                        ? <CreatePostPage />
                    : <PlaceholderPage title={label} />
              }
            />
          ))}
          <Route path="profile/:userId" element={<ProfilePage />} />
          <Route path="*" element={<PlaceholderPage title="Page not found" />} />
        </Route>
      </Route>
    </Routes>
  );
}
