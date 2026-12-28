import { useEffect, useMemo, useState } from 'react';
import { ArrowLeft, Image, MessageCircle, Send, UserRound } from 'lucide-react';
import { api, socialGraphApi } from '../../lib/api';

const API_BASE = '/api/v1/social-graph';
const DISCOVER_URL = '/api/v1/identity-profile/user/discover?limit=100';

const messageFrom = (error) => (
  error.response?.data?.detail
    ?? error.response?.data?.message
    ?? 'Could not load your conversations. Please try again.'
);

export default function MessagesPage() {
  const [contacts, setContacts] = useState([]);
  const [selectedId, setSelectedId] = useState('');
  const [messages, setMessages] = useState({});
  const [draft, setDraft] = useState('');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  useEffect(() => {
    const loadContacts = async () => {
      try {
        const [following, followers, profiles] = await Promise.all([
          socialGraphApi.get(`${API_BASE}/me/following`),
          socialGraphApi.get(`${API_BASE}/me/followers`),
          api.get(DISCOVER_URL),
        ]);
        const profileById = new Map(profiles.data.map((profile) => [profile.id, profile]));
        const connectionIds = [...new Set([
          ...following.data.map(({ userId }) => userId),
          ...followers.data.map(({ userId }) => userId),
        ])];
        const list = connectionIds.map((id) => ({
          id,
          handle: profileById.get(id)?.handle ?? `user-${id.slice(-6)}`,
        }));
        setContacts(list);
        setSelectedId((current) => current || list[0]?.id || '');
      } catch (requestError) {
        setError(messageFrom(requestError));
      } finally {
        setLoading(false);
      }
    };
    loadContacts();
  }, []);

  const selectedContact = useMemo(
    () => contacts.find(({ id }) => id === selectedId),
    [contacts, selectedId],
  );

  const sendMessage = (event) => {
    event.preventDefault();
    const text = draft.trim();
    if (!text || !selectedId) return;
    setMessages((current) => ({
      ...current,
      [selectedId]: [...(current[selectedId] ?? []), { id: crypto.randomUUID(), text }],
    }));
    setDraft('');
  };

  return (
    <section className="messages-page">
      <header className="messages-heading">
        <div>
          <p className="social-eyebrow">Stay close</p>
          <h1>Messages</h1>
          <p>Conversations with people in your circle.</p>
        </div>
        <span className="social-heading-icon" aria-hidden="true"><MessageCircle size={22} /></span>
      </header>
      {error && <p className="social-message error" role="alert">{error}</p>}
      <div className={selectedContact ? 'messages-inbox conversation-open' : 'messages-inbox'}>
        <aside className="messages-contacts" aria-label="Conversations">
          <h2>Messages</h2>
          {loading ? (
            <p className="messages-empty">Loading your circle…</p>
          ) : contacts.length ? contacts.map((contact) => (
            <button
              type="button"
              key={contact.id}
              className={selectedId === contact.id ? 'message-contact active' : 'message-contact'}
              onClick={() => setSelectedId(contact.id)}
            >
              <span className="message-avatar">{contact.handle.slice(0, 2).toUpperCase()}</span>
              <span className="message-contact-copy">
                <strong>@{contact.handle}</strong>
                <small>Start a conversation</small>
              </span>
            </button>
          )) : (
            <p className="messages-empty">Follow someone or accept a follower to start a conversation.</p>
          )}
        </aside>

        <section className="message-thread" aria-label="Message thread">
          {selectedContact ? (
            <>
              <header className="message-thread-header">
                <button
                  className="messages-back"
                  type="button"
                  aria-label="Back to conversations"
                  onClick={() => setSelectedId('')}
                >
                  <ArrowLeft size={19} />
                </button>
                <span className="message-avatar">{selectedContact.handle.slice(0, 2).toUpperCase()}</span>
                <strong>@{selectedContact.handle}</strong>
              </header>
              <div className="message-thread-body" aria-live="polite">
                {messages[selectedId]?.length ? messages[selectedId].map((message) => (
                  <div className="message-bubble outgoing" key={message.id}>{message.text}</div>
                )) : (
                  <div className="message-thread-empty">
                    <span className="message-thread-avatar"><UserRound size={25} /></span>
                    <strong>@{selectedContact.handle}</strong>
                    <span>Say hello and start a conversation.</span>
                  </div>
                )}
              </div>
              <form className="message-composer" onSubmit={sendMessage}>
                <button type="button" aria-label="Add an image" disabled>
                  <Image size={20} />
                </button>
                <input
                  aria-label="Write a message"
                  placeholder="Message..."
                  value={draft}
                  onChange={(event) => setDraft(event.target.value)}
                />
                <button
                  className="message-send"
                  type="submit"
                  aria-label="Send message"
                  disabled={!draft.trim()}
                >
                  <Send size={19} />
                </button>
              </form>
              <p className="messages-preview-note">Messaging is a preview; messages are not saved yet.</p>
            </>
          ) : (
            <div className="message-thread-empty">
              <span className="message-thread-avatar"><MessageCircle size={25} /></span>
              <strong>Your messages</strong>
              <span>Choose someone from your circle to start a conversation.</span>
            </div>
          )}
        </section>
      </div>
    </section>
  );
}
