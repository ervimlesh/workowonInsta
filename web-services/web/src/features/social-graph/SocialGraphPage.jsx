import { useCallback, useEffect, useState } from 'react';
import { ArrowRight, Check, Clock3, Link2, UserMinus, UserPlus, UserRoundX, UsersRound, X } from 'lucide-react';
import { Link } from 'react-router-dom';
import { api, getUserProfiles, socialGraphApi } from '../../lib/api';
import { profileName, visibleHandle } from '../../lib/profile';
import { useSession } from '../../state/session';

const API_BASE = '/api/v1/social-graph';
const USER_ID_PATTERN = /^[a-f\d]{24}$/i;
const tabs = [
  ['followers', 'Followers'],
  ['following', 'Following'],
  ['requests', 'Requests'],
  ['sent', 'Sent'],
  ['blocked', 'Blocked'],
];

const messageFrom = (error) => (
  error.response?.data?.detail
    ?? error.response?.data?.message
    ?? 'Could not complete that action. Please try again.'
);

const displayNameFor = (userId, peopleById) => profileName(peopleById[userId]);

function ConnectionRow({ connection, actions, busy, peopleById }) {
  const person = peopleById[connection.userId];
  const displayName = displayNameFor(connection.userId, peopleById);
  return (
    <article className="connection-row">
      <div className="connection-avatar" aria-hidden="true">
        {displayName.slice(0, 1).toUpperCase()}
      </div>
      <Link className="connection-identity connection-profile-button" to={`/profile/${connection.userId}`}>
        <strong>{displayName}</strong>
        <span>{visibleHandle(person?.handle) ? `@${person.handle}` : 'View profile and posts'}</span>
      </Link>
      <div className="connection-actions">
        {actions.map((action) => (
          <button
            key={action.label}
            className={action.kind === 'primary' ? 'connection-button primary' : 'connection-button'}
            type="button"
            disabled={busy}
            onClick={() => action.run(connection.userId)}
            aria-label={`${action.label} ${displayName}`}
          >
            <action.Icon size={15} />
            <span>{action.label}</span>
          </button>
        ))}
      </div>
    </article>
  );
}

export default function SocialGraphPage() {
  const user = useSession((state) => state.user);
  const [activeTab, setActiveTab] = useState('followers');
  const [summary, setSummary] = useState(null);
  const [lists, setLists] = useState({ followers: [], following: [], requests: [], sent: [], blocked: [] });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [targetId, setTargetId] = useState('');
  const [lookup, setLookup] = useState(null);
  const [lookingUp, setLookingUp] = useState(false);
  const [busyId, setBusyId] = useState('');
  const [peopleById, setPeopleById] = useState({});
  const [lookupProfile, setLookupProfile] = useState(null);

  const loadGraph = useCallback(async (showLoading = false) => {
    if (showLoading) setLoading(true);
    try {
      const [summaryResponse, followersResponse, followingResponse, requestsResponse, sentResponse, blockedResponse] =
        await Promise.all([
          socialGraphApi.get(`${API_BASE}/me/summary`),
          socialGraphApi.get(`${API_BASE}/me/followers`),
          socialGraphApi.get(`${API_BASE}/me/following`),
          socialGraphApi.get(`${API_BASE}/me/requests`),
          socialGraphApi.get(`${API_BASE}/me/outgoing-requests`),
          socialGraphApi.get(`${API_BASE}/me/blocked`),
        ]);
      setSummary(summaryResponse.data);
      setLists({
        followers: followersResponse.data,
        following: followingResponse.data,
        requests: requestsResponse.data,
        sent: sentResponse.data,
        blocked: blockedResponse.data,
      });
      getUserProfiles([
        ...followersResponse.data,
        ...followingResponse.data,
        ...requestsResponse.data,
        ...sentResponse.data,
        ...blockedResponse.data,
      ].map(({ userId }) => userId))
        .then((people) => setPeopleById((current) => ({
          ...current,
          ...Object.fromEntries(people.map((person) => [person.id, person])),
        })))
        .catch((requestError) => setError(messageFrom(requestError)));
      setError('');
    } catch (requestError) {
      setError(messageFrom(requestError));
    } finally {
      if (showLoading) setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadGraph(true);
  }, [loadGraph]);

  useEffect(() => {
    api.get('/api/v1/identity-profile/user/discover?limit=100')
      .then(({ data }) => setPeopleById((current) => ({
        ...current,
        ...Object.fromEntries(data.map((person) => [person.id, person])),
      })))
      .catch((requestError) => setError(messageFrom(requestError)));
  }, []);

  const performAction = async (userId, endpoint, method, successMessage) => {
    setBusyId(userId);
    setError('');
    setNotice('');
    try {
      await socialGraphApi.request({ url: `${API_BASE}${endpoint}`, method });
      window.dispatchEvent(new Event('social-graph-updated'));
      await loadGraph();
      setNotice(successMessage);
      if (lookup?.userId === userId) {
        const [relationshipResponse, profileResponse] = await Promise.all([
          socialGraphApi.get(`${API_BASE}/users/${userId}/relationship`),
          api.get(`/api/v1/identity-profile/user/${encodeURIComponent(userId)}`),
        ]);
        setLookup(relationshipResponse.data);
        setLookupProfile(profileResponse.data);
      }
    } catch (requestError) {
      setError(messageFrom(requestError));
    } finally {
      setBusyId('');
    }
  };

  const lookupUser = async (event) => {
    event.preventDefault();
    const userId = targetId.trim();
    if (!USER_ID_PATTERN.test(userId)) {
      setError('Enter a valid 24-character profile ID.');
      setLookup(null);
      return;
    }

    setLookingUp(true);
    setError('');
    setNotice('');
    try {
      const { data } = await socialGraphApi.get(`${API_BASE}/users/${userId}/relationship`);
      setLookup(data);
    } catch (requestError) {
      setError(messageFrom(requestError));
      setLookup(null);
    } finally {
      setLookingUp(false);
    }
  };

  const actionsFor = (tab, userId) => {
    if (tab === 'followers') {
      return [
        {
          label: 'Follow back',
          kind: 'primary',
          Icon: UserPlus,
          run: (id) => performAction(id, `/users/${id}/follow-back`, 'POST', 'You are now following them.'),
        },
        {
          label: 'Remove',
          Icon: UserMinus,
          run: (id) => performAction(id, `/followers/${id}`, 'DELETE', 'Follower removed.'),
        },
      ];
    }
    if (tab === 'following') {
      return [{
        label: 'Unfollow',
        Icon: UserMinus,
        run: (id) => performAction(id, `/users/${id}/follow`, 'DELETE', 'You unfollowed this account.'),
      }];
    }
    if (tab === 'requests') {
      return [
        {
          label: 'Accept',
          kind: 'primary',
          Icon: Check,
          run: (id) => performAction(id, `/requests/${id}/accept`, 'POST', 'Follow request accepted.'),
        },
        {
          label: 'Reject',
          Icon: X,
          run: (id) => performAction(id, `/requests/${id}/reject`, 'POST', 'Follow request rejected.'),
        },
      ];
    }
    if (tab === 'sent') {
      return [{
        label: 'Cancel',
        Icon: X,
        run: (id) => performAction(id, `/requests/${id}`, 'DELETE', 'Follow request canceled.'),
      }];
    }
    return [{
      label: 'Unblock',
      Icon: UserRoundX,
      run: (id) => performAction(id, `/users/${id}/block`, 'DELETE', 'Account unblocked.'),
    }];
  };

  const currentList = lists[activeTab];

  return (
    <section className="social-graph-page">
      <header className="social-page-heading">
        <div>
          <p className="social-eyebrow">Your people</p>
          <h1>Connections</h1>
          <p>Follow people, manage requests, and shape your circle.</p>
        </div>
        <div className="social-heading-icon" aria-hidden="true"><UsersRound size={23} /></div>
      </header>

      {summary && (
        <div className="social-stats" aria-label="Connection statistics">
          <div><strong>{summary.followerCount}</strong><span>Followers</span></div>
          <div><strong>{summary.followingCount}</strong><span>Following</span></div>
          <div><strong>{summary.incomingRequestCount}</strong><span>Requests</span></div>
          <div><strong>{summary.blockedCount}</strong><span>Blocked</span></div>
        </div>
      )}

      <section className="find-people-card" aria-labelledby="find-people-title">
        <div className="find-people-copy">
          <span className="find-people-icon"><UserPlus size={19} /></span>
          <div>
            <h2 id="find-people-title">Find someone</h2>
            <p>Enter a profile ID to follow or send a request.</p>
          </div>
        </div>
        <form className="find-people-form" onSubmit={lookupUser}>
          <label className="visually-hidden" htmlFor="profile-id">Profile ID</label>
          <input
            id="profile-id"
            value={targetId}
            onChange={(event) => setTargetId(event.target.value)}
            placeholder="24-character profile ID"
            maxLength={24}
            autoComplete="off"
          />
          <button type="submit" disabled={lookingUp}>
            {lookingUp ? 'Checking…' : 'View profile'}
            {!lookingUp && <ArrowRight size={16} />}
          </button>
        </form>
        {user?.id && (
          <p className="your-profile-id">
            Your profile ID <code>{user.id}</code>
          </p>
        )}
        {lookup && (
          <div className="profile-lookup">
            <div className="connection-avatar" aria-hidden="true">
              {(lookupProfile?.displayName ?? lookupProfile?.handle ?? 'U').slice(0, 1).toUpperCase()}
            </div>
            <div className="connection-identity">
              <Link to={`/profile/${lookup.userId}`} className="profile-result-name">
                {lookupProfile?.displayName ?? displayNameFor(lookup.userId, peopleById)}
              </Link>
              <span>{lookupProfile?.handle ? `@${lookupProfile.handle}` : 'Profile'}</span>
              <span title={lookup.userId}>ID: {lookup.userId}</span>
              <span className="relationship-summary">
                {lookup.followsYou ? 'Follows you' : 'Not following you'}
                {lookup.following ? ' · You follow them' : ''}
              </span>
            </div>
            <div className="connection-actions">
              {lookup.blockedByMe ? (
                <button
                  className="connection-button"
                  type="button"
                  disabled={Boolean(busyId)}
                  onClick={() => performAction(lookup.userId, `/users/${lookup.userId}/block`, 'DELETE', 'Account unblocked.')}
                >
                  Unblock
                </button>
              ) : lookup.blockedYou ? (
                <span className="relationship-note">This account has blocked you</span>
              ) : (
                <>
                  <button
                    className="connection-button primary"
                    type="button"
                    disabled={Boolean(busyId) || lookup.following}
                    onClick={() => performAction(
                      lookup.userId,
                      `/users/${lookup.userId}/follow`,
                      'POST',
                      'You are now following them.',
                    )}
                  >
                    <UserPlus size={15} />
                    {lookup.following ? 'Following' : 'Follow'}
                  </button>
                  <button
                    className="connection-button"
                    type="button"
                    disabled={Boolean(busyId) || lookup.following}
                    onClick={() => performAction(
                      lookup.userId,
                      lookup.outgoingRequestPending
                        ? `/requests/${lookup.userId}`
                        : `/users/${lookup.userId}/requests`,
                      lookup.outgoingRequestPending ? 'DELETE' : 'POST',
                      lookup.outgoingRequestPending ? 'Follow request canceled.' : 'Follow request sent.',
                    )}
                  >
                    <Clock3 size={15} />
                    {lookup.outgoingRequestPending ? 'Cancel request' : 'Request'}
                  </button>
                  {lookup.incomingRequestPending && (
                    <button
                      className="connection-button"
                      type="button"
                      disabled={Boolean(busyId)}
                      onClick={() => performAction(
                        lookup.userId,
                        `/requests/${lookup.userId}/accept`,
                        'POST',
                        'Follow request accepted.',
                      )}
                    >
                      Accept
                    </button>
                  )}
                  <button
                    className="connection-button"
                    type="button"
                    disabled={Boolean(busyId)}
                    onClick={() => performAction(
                      lookup.userId,
                      `/users/${lookup.userId}/block`,
                      'POST',
                      'Account blocked and relationships removed.',
                    )}
                  >
                    Block
                  </button>
                </>
              )}
            </div>
          </div>
        )}
      </section>

      {error && <p className="social-message error" role="alert">{error}</p>}
      {notice && <p className="social-message success" role="status">{notice}</p>}

      <section className="connections-card" aria-label="Your connections">
        <div className="connections-card-heading">
          <div>
            <h2>Your circle</h2>
            <p>Manage your followers and follow requests.</p>
          </div>
          <button className="refresh-connections" type="button" onClick={() => loadGraph(true)}>
            <Link2 size={15} />
            Refresh
          </button>
        </div>
        <div className="connection-tabs" role="tablist" aria-label="Connection lists">
          {tabs.map(([id, label]) => (
            <button
              key={id}
              className={activeTab === id ? 'connection-tab active' : 'connection-tab'}
              type="button"
              role="tab"
              aria-selected={activeTab === id}
              onClick={() => setActiveTab(id)}
            >
              {label}
              {id === 'requests' && summary?.incomingRequestCount > 0 && (
                <span className="request-count">{summary.incomingRequestCount}</span>
              )}
            </button>
          ))}
        </div>
        {loading ? (
          <div className="connections-empty">Loading your connections…</div>
        ) : currentList.length ? (
          <div className="connection-list">
            {currentList.map((connection) => (
              <ConnectionRow
                key={connection.userId}
                connection={connection}
                actions={actionsFor(activeTab, connection.userId)}
                busy={busyId === connection.userId}
                peopleById={peopleById}
              />
            ))}
          </div>
        ) : (
          <div className="connections-empty">
            <span className="connections-empty-icon"><UsersRound size={22} /></span>
            <strong>
              {activeTab === 'requests' ? 'You’re all caught up' : `No ${activeTab} yet`}
            </strong>
            <span>
              {activeTab === 'requests'
                ? 'New follow requests will show up here.'
                : 'When people connect with you, they’ll appear here.'}
            </span>
          </div>
        )}
      </section>
    </section>
  );
}
