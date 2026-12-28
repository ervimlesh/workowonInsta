import { useCallback, useEffect, useRef, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { Bookmark, Grid3X3, PlaySquare, Repeat2, X } from 'lucide-react';
import { api, contentPostApi, getUserProfiles, socialGraphApi } from '../../lib/api';
import { profileName, visibleHandle } from '../../lib/profile';
import MediaImage from '../posts/MediaImage';
import { useSession } from '../../state/session';

const API_BASE = '/api/v1/social-graph';
const CONTENT_BASE = '/api/v1';
const tabs = [
  ['posts', 'Posts', Grid3X3],
  ['saved', 'Saved', Bookmark],
  ['tagged', 'Tagged', Repeat2],
  ['reels', 'Reels', PlaySquare],
];

const messageFrom = (error) => (
  error.response?.data?.detail
    ?? error.response?.data?.message
    ?? 'Could not complete that action. Please try again.'
);

export default function ProfilePage() {
  const { userId } = useParams();
  const navigate = useNavigate();
  const user = useSession((state) => state.user);
  const setUser = useSession((state) => state.setUser);
  const ownProfile = !userId || userId === 'me' || userId === user?.id;
  const profileId = ownProfile ? user?.id : userId;
  const [profile, setProfile] = useState(null);
  const [summary, setSummary] = useState(null);
  const [relationship, setRelationship] = useState(null);
  const [posts, setPosts] = useState([]);
  const [postsLoading, setPostsLoading] = useState(true);
  const [postsError, setPostsError] = useState('');
  const [graphError, setGraphError] = useState('');
  const [activeTab, setActiveTab] = useState('posts');
  const [connections, setConnections] = useState([]);
  const [peopleById, setPeopleById] = useState({});
  const [listType, setListType] = useState('');
  const [loading, setLoading] = useState(true);
  const [loadingList, setLoadingList] = useState(false);
  const [busyId, setBusyId] = useState('');
  const [error, setError] = useState('');
  const [editingName, setEditingName] = useState(false);
  const [displayNameDraft, setDisplayNameDraft] = useState('');
  const [savingName, setSavingName] = useState(false);
  const profileRequestId = useRef(0);

  const loadProfile = useCallback(async () => {
    if (!profileId) return;
    const requestId = ++profileRequestId.current;
    setLoading(true);
    setError('');
    setGraphError('');
    setPostsError('');
    setPostsLoading(true);
    try {
      const profilePath = ownProfile
        ? '/api/v1/identity-profile/auth/me'
        : `/api/v1/identity-profile/user/${encodeURIComponent(profileId)}`;
      const profileRequest = api.get(profilePath);
      const summaryPath = ownProfile
        ? `${API_BASE}/me/summary`
        : `${API_BASE}/users/${encodeURIComponent(profileId)}/summary`;
      const listPath = ownProfile
        ? `${CONTENT_BASE}/me/posts`
        : `${CONTENT_BASE}/users/${encodeURIComponent(profileId)}/posts`;
      contentPostApi.get(listPath)
        .then(({ data }) => {
          if (requestId === profileRequestId.current) {
            setPosts(data);
            setPostsError('');
            setPostsLoading(false);
          }
        })
        .catch((requestError) => {
          if (requestId === profileRequestId.current) {
            setPosts([]);
            setPostsError(messageFrom(requestError));
            setPostsLoading(false);
          }
        });

      const [profileResult, summaryResult, relationshipResult] = await Promise.allSettled([
        profileRequest,
        socialGraphApi.get(summaryPath),
        ownProfile
          ? Promise.resolve({ data: null })
          : socialGraphApi.get(`${API_BASE}/users/${encodeURIComponent(profileId)}/relationship`),
      ]);
      if (requestId !== profileRequestId.current) return;
      if (profileResult.status === 'rejected') throw profileResult.reason;

      setProfile(profileResult.value.data);
      setDisplayNameDraft(profileResult.value.data.displayName ?? '');
      if (ownProfile) setUser(profileResult.value.data);
      if (summaryResult.status === 'fulfilled') {
        setSummary(summaryResult.value.data);
      } else {
        setGraphError(messageFrom(summaryResult.reason));
      }
      if (relationshipResult.status === 'fulfilled') {
        setRelationship(relationshipResult.value.data);
      } else {
        setGraphError(messageFrom(relationshipResult.reason));
      }
    } catch (requestError) {
      if (requestId !== profileRequestId.current) return;
      setError(messageFrom(requestError));
      setProfile(null);
      setPostsLoading(false);
    } finally {
      if (requestId === profileRequestId.current) setLoading(false);
    }
  }, [ownProfile, profileId, setUser]);

  useEffect(() => {
    loadProfile();
    return () => { profileRequestId.current += 1; };
  }, [loadProfile]);

  useEffect(() => {
    api.get('/api/v1/identity-profile/user/discover?limit=100')
      .then(({ data }) => setPeopleById((current) => ({
        ...current,
        ...Object.fromEntries(data.map((person) => [person.id, person])),
      })))
      .catch((requestError) => setError(messageFrom(requestError)));
  }, []);

  const openList = async (type) => {
    if (!profileId) return;
    setListType(type);
    setLoadingList(true);
    setError('');
    try {
      const path = ownProfile
        ? `${API_BASE}/me/${type}`
        : `${API_BASE}/users/${encodeURIComponent(profileId)}/${type}`;
      const { data } = await socialGraphApi.get(path);
      setConnections(data);
      getUserProfiles(data.map(({ userId }) => userId))
        .then((people) => setPeopleById((current) => ({
          ...current,
          ...Object.fromEntries(people.map((person) => [person.id, person])),
        })))
        .catch((requestError) => setError(messageFrom(requestError)));
    } catch (requestError) {
      setError(messageFrom(requestError));
      setConnections([]);
    } finally {
      setLoadingList(false);
    }
  };

  const updateConnection = async (connectionId) => {
    setBusyId(connectionId);
    setError('');
    try {
      const endpoint = listType === 'followers'
        ? `${API_BASE}/followers/${encodeURIComponent(connectionId)}`
        : `${API_BASE}/users/${encodeURIComponent(connectionId)}/follow`;
      await socialGraphApi.delete(endpoint);
      window.dispatchEvent(new Event('social-graph-updated'));
      await Promise.all([openList(listType), loadProfile()]);
    } catch (requestError) {
      setError(messageFrom(requestError));
    } finally {
      setBusyId('');
    }
  };

  const toggleFollow = async () => {
    if (!profileId || !relationship) return;
    setBusyId(profileId);
    setError('');
    try {
      const method = relationship.following ? 'delete' : 'post';
      await socialGraphApi[method](`${API_BASE}/users/${encodeURIComponent(profileId)}/follow`);
      window.dispatchEvent(new Event('social-graph-updated'));
      await loadProfile();
    } catch (requestError) {
      setError(messageFrom(requestError));
    } finally {
      setBusyId('');
    }
  };

  const saveDisplayName = async (event) => {
    event.preventDefault();
    setSavingName(true);
    setError('');
    try {
      const { data } = await api.patch('/api/v1/identity-profile/auth/me', {
        displayName: displayNameDraft,
      });
      setProfile(data);
      setUser(data);
      setDisplayNameDraft(data.displayName);
      setEditingName(false);
    } catch (requestError) {
      setError(messageFrom(requestError));
    } finally {
      setSavingName(false);
    }
  };

  const updatePost = async (post) => {
    const caption = window.prompt('Edit your post', post.caption);
    if (caption === null || caption.trim() === post.caption) return;
    setBusyId(post.id);
    setError('');
    try {
      await contentPostApi.patch(`${CONTENT_BASE}/posts/${encodeURIComponent(post.id)}`, {
        caption: caption.trim(),
      });
      await loadProfile();
    } catch (requestError) {
      setError(messageFrom(requestError));
    } finally {
      setBusyId('');
    }
  };

  const deletePost = async (post) => {
    if (!window.confirm('Delete this post? This cannot be undone.')) return;
    setBusyId(post.id);
    setError('');
    try {
      await contentPostApi.delete(`${CONTENT_BASE}/posts/${encodeURIComponent(post.id)}`);
      setPosts((current) => current.filter(({ id }) => id !== post.id));
    } catch (requestError) {
      setError(messageFrom(requestError));
    } finally {
      setBusyId('');
    }
  };

  const displayName = profileName(profile, ownProfile);
  const handle = visibleHandle(profile?.handle);

  if (loading && !profile) {
    return <section className="profile-page"><p className="social-message">Loading profile…</p></section>;
  }

  return (
    <section className="profile-page">
      {profile && (
        <>
          <header className="profile-header">
            <div className="profile-avatar" aria-label={`${displayName} profile`}>
              <span>{displayName.slice(0, 1).toUpperCase()}</span>
            </div>
            <div className="profile-details">
              <div className="profile-title-row">
                <h1>{handle || displayName}</h1>
              </div>
              <div className="profile-stats">
                <span><strong>{posts.length}</strong> posts</span>
                <button type="button" onClick={() => openList('followers')}>
                  <strong>{summary?.followerCount ?? 0}</strong> followers
                </button>
                <button type="button" onClick={() => openList('following')}>
                  <strong>{summary?.followingCount ?? 0}</strong> following
                </button>
              </div>
              <strong className="profile-display-name">{displayName}</strong>
              {handle && <span className="profile-handle">@{handle}</span>}
              <code className="profile-id">{profile.id}</code>
              {ownProfile && editingName ? (
                <form className="profile-name-form" onSubmit={saveDisplayName}>
                  <label className="visually-hidden" htmlFor="profile-display-name">Display name</label>
                  <input
                    id="profile-display-name"
                    value={displayNameDraft}
                    onChange={(event) => setDisplayNameDraft(event.target.value)}
                    maxLength={50}
                    required
                  />
                  <button type="submit" disabled={savingName}>{savingName ? 'Saving…' : 'Save name'}</button>
                  <button type="button" onClick={() => setEditingName(false)}>Cancel</button>
                </form>
              ) : (
                <div className="profile-actions">
                  {ownProfile ? (
                    <>
                      <button type="button" onClick={() => setEditingName(true)}>
                        {profile.displayName ? 'Edit profile' : 'Add your name'}
                      </button>
                      <button type="button" onClick={() => navigate('/create')}>Create post</button>
                    </>
                  ) : (
                    <>
                      <button
                        type="button"
                        disabled={busyId === profileId || relationship?.blockedYou}
                        onClick={toggleFollow}
                      >
                        {relationship?.following ? 'Following' : 'Follow'}
                      </button>
                      <button type="button" onClick={() => navigate('/messages')}>Message</button>
                    </>
                  )}
                </div>
              )}
            </div>
          </header>

          <div className="profile-highlights" aria-label="Profile highlights">
            {ownProfile && <button type="button" className="profile-highlight new" onClick={() => navigate('/create')}>
              <span>+</span><strong>New</strong>
            </button>}
          </div>

          <div className="profile-tabs" role="tablist" aria-label="Profile content">
            {tabs.map(([id, label, Icon]) => (
              <button
                key={id}
                type="button"
                role="tab"
                aria-selected={activeTab === id}
                className={activeTab === id ? 'active' : ''}
                onClick={() => setActiveTab(id)}
              >
                <Icon size={17} />
                <span>{label}</span>
              </button>
            ))}
          </div>

          {postsLoading ? (
            <div className="profile-grid-empty"><span>Loading posts…</span></div>
          ) : postsError ? (
            <div className="profile-grid-empty" role="alert">
              <strong>Posts are temporarily unavailable</strong>
              <span>{postsError}</span>
            </div>
          ) : activeTab === 'posts' && posts.length > 0 ? (
            <div className="profile-post-grid">
              {posts.map((post) => (
                <article className="profile-post-card" key={post.id}>
                  <p>{post.caption}</p>
                  {post.media?.map((media) => (
                    <MediaImage key={media.mediaId} mediaId={media.mediaId} alt={media.altText ?? ''} />
                  ))}
                  <time dateTime={post.publishedAt ?? post.createdAt}>
                    {post.publishedAt
                      ? new Date(post.publishedAt).toLocaleDateString()
                      : new Date(post.createdAt).toLocaleDateString()}
                  </time>
                  {ownProfile && (
                    <div>
                      <button type="button" disabled={busyId === post.id} onClick={() => updatePost(post)}>Edit</button>
                      <button type="button" disabled={busyId === post.id} onClick={() => deletePost(post)}>Delete</button>
                    </div>
                  )}
                </article>
              ))}
            </div>
          ) : (
            <div className="profile-grid-empty">
              <strong>
                {activeTab === 'posts'
                  ? ownProfile ? 'Share your first post' : 'No posts yet'
                  : `No ${activeTab} yet`}
              </strong>
              <span>{activeTab === 'posts' ? 'Published posts will appear here.' : `Your ${activeTab} will appear here.`}</span>
              {ownProfile && activeTab === 'posts' && (
                <button type="button" onClick={() => navigate('/create')}>Create a post</button>
              )}
            </div>
          )}
        </>
      )}

      {error && <p className="social-message error" role="alert">{error}</p>}
      {graphError && <p className="social-message error" role="alert">{graphError}</p>}

      {listType && (
        <div className="connection-modal-backdrop" role="presentation" onMouseDown={(event) => {
          if (event.target === event.currentTarget) setListType('');
        }}>
          <section
            className="connection-modal"
            role="dialog"
            aria-modal="true"
            aria-labelledby="connection-modal-title"
          >
            <header>
              <h2 id="connection-modal-title">{listType === 'followers' ? 'Followers' : 'Following'}</h2>
              <button type="button" aria-label="Close connections" onClick={() => setListType('')}>
                <X size={19} />
              </button>
            </header>
            {loadingList ? (
              <p className="connection-modal-empty">Loading connections…</p>
            ) : connections.length ? (
              <div className="connection-modal-list">
                {connections.map(({ userId: connectionId, since }) => {
                  const person = peopleById[connectionId];
                  const connectionName = profileName(person);
                  return (
                    <article className="connection-row" key={connectionId}>
                      <span className="connection-avatar" aria-hidden="true">
                        {connectionName.slice(0, 1).toUpperCase()}
                      </span>
                      <button
                        className="connection-identity connection-profile-button"
                        type="button"
                        onClick={() => {
                          setListType('');
                          navigate(`/profile/${connectionId}`);
                        }}
                      >
                        <strong>{connectionName}</strong>
                        <span>
                          {visibleHandle(person?.handle)
                            ? `@${person.handle}`
                            : since ? `Connected ${new Date(since).toLocaleDateString()}` : 'View profile'}
                        </span>
                      </button>
                      {ownProfile && (
                        <button
                          className="connection-button"
                          type="button"
                          disabled={busyId === connectionId}
                          onClick={() => updateConnection(connectionId)}
                        >
                          {busyId === connectionId
                            ? 'Updating…'
                            : listType === 'followers' ? 'Remove' : 'Unfollow'}
                        </button>
                      )}
                    </article>
                  );
                })}
              </div>
            ) : (
              <p className="connection-modal-empty">No {listType} yet.</p>
            )}
          </section>
        </div>
      )}
    </section>
  );
}
