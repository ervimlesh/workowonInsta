import { useState } from 'react';
import {
  Bookmark, Heart, MessageCircle, MoreHorizontal, Plus, Send, Smile,
  X,
} from 'lucide-react';
import { contentPostApi } from '../../lib/api';
import { useSession } from '../../state/session';

const stories = [
  { name: 'Your story', image: 'photo-1534528741775-53994a69daeb', own: true },
  { name: 'suraj_kumar', image: 'photo-1500648767791-00dcc994a43e' },
  { name: 't_e_j_a', image: 'photo-1531123897727-8f129e1688ce' },
  { name: 'ranjeet', image: 'photo-1506794778202-cad84cf45f1d' },
  { name: 'meghna.art', image: 'photo-1544005313-94ddf0286df2' },
  { name: 'thelocaledit', image: 'photo-1524504388940-b1c1722653e1' },
  { name: 'rohan.travels', image: 'photo-1506794778202-cad84cf45f1d' },
];

const initialPosts = [
  {
    id: 1,
    name: 'everyday.india',
    location: 'Jaipur, Rajasthan',
    avatar: 'photo-1535713875002-d1d0cf377fde',
    image: 'photo-1477587458883-47145ed94245',
    caption: 'A little colour, a lot of history. Some places just stay with you.',
    likes: 1284,
    time: '2 hours ago',
    tone: 'rose',
  },
  {
    id: 2,
    name: 'slowmornings',
    location: 'A quiet Sunday',
    avatar: 'photo-1534528741775-53994a69daeb',
    image: 'photo-1445116572660-236099ec97a0',
    caption: 'Taking the long way into the day. What is everyone reading lately?',
    likes: 642,
    time: '5 hours ago',
    tone: 'amber',
  },
];

const imageUrl = (id, width = 900) => (
  `https://images.unsplash.com/${id}?auto=format&fit=crop&w=${width}&q=85`
);

function Avatar({ image, name, size = 'normal', ring = false }) {
  return (
    <span className={`avatar-wrap ${ring ? 'has-story-ring' : ''} avatar-${size}`}>
      <img src={imageUrl(image, 120)} alt="" />
      {name && <span className="visually-hidden">{name}</span>}
    </span>
  );
}

function StoryViewer({ story, onClose }) {
  return (
    <div className="story-viewer-backdrop" role="presentation" onClick={onClose}>
      <section
        className="story-viewer"
        role="dialog"
        aria-modal="true"
        aria-label={`${story.name}'s story`}
        onClick={(event) => event.stopPropagation()}
      >
        <img src={imageUrl(story.image, 720)} alt="" />
        <div className="story-viewer-shade" />
        <div className="story-progress"><span /></div>
        <div className="story-viewer-header">
          <Avatar image={story.image} size="small" />
          <strong>{story.name}</strong>
          <span>3h</span>
          <button type="button" aria-label="Close story" onClick={onClose}><X size={21} /></button>
        </div>
        <p className="story-viewer-caption">A moment worth keeping ✨</p>
      </section>
    </div>
  );
}

function PostCard({ post, onLike, onSave, onComment }) {
  const [comment, setComment] = useState('');
  const [commentCount, setCommentCount] = useState(18);

  const submitComment = (event) => {
    event.preventDefault();
    if (!comment.trim()) return;
    setCommentCount((count) => count + 1);
    onComment(post.id, comment.trim());
    setComment('');
  };

  return (
    <article className="feed-post">
      <header className="feed-post-header">
        <Avatar image={post.avatar} size="small" ring />
        <div className="feed-post-author">
          <strong>{post.name}</strong>
          <span>{post.location}</span>
        </div>
        <button className="icon-button feed-more" type="button" aria-label="More post options">
          <MoreHorizontal size={21} />
        </button>
      </header>
      {post.image ? (
        <div className={`feed-post-image tone-${post.tone}`}>
          <img src={imageUrl(post.image)} alt={`Post shared by ${post.name}`} loading="lazy" />
        </div>
      ) : (
        <div className="feed-post-text-art">
          <span>YOUR MOMENT</span>
          <p>{post.caption}</p>
        </div>
      )}
      <div className="feed-post-content">
        <div className="feed-post-actions">
          <button className={`icon-button ${post.liked ? 'is-liked' : ''}`} type="button" onClick={() => onLike(post.id)} aria-label={post.liked ? 'Unlike post' : 'Like post'}>
            <Heart size={23} fill={post.liked ? 'currentColor' : 'none'} />
          </button>
          <button className="icon-button" type="button" aria-label="Comment on post" onClick={() => document.getElementById(`comment-${post.id}`)?.focus()}>
            <MessageCircle size={22} />
          </button>
          <button className="icon-button" type="button" aria-label="Share post">
            <Send size={21} />
          </button>
          <button className={`icon-button save-post ${post.saved ? 'is-saved' : ''}`} type="button" onClick={() => onSave(post.id)} aria-label={post.saved ? 'Remove saved post' : 'Save post'}>
            <Bookmark size={21} fill={post.saved ? 'currentColor' : 'none'} />
          </button>
        </div>
        <strong className="feed-like-count">{post.likes.toLocaleString()} likes</strong>
        <p className="feed-caption"><strong>{post.name}</strong> {post.caption}</p>
        <button className="view-comments" type="button" onClick={() => document.getElementById(`comment-${post.id}`)?.focus()}>
          View all {commentCount} comments
        </button>
        <time>{post.time}</time>
        <form className="feed-comment-form" onSubmit={submitComment}>
          <label className="visually-hidden" htmlFor={`comment-${post.id}`}>Add a comment</label>
          <input
            id={`comment-${post.id}`}
            value={comment}
            onChange={(event) => setComment(event.target.value)}
            placeholder="Add a comment…"
            maxLength={300}
          />
          <button type="button" aria-label="Add emoji"><Smile size={17} /></button>
          {comment.trim() && <button className="comment-submit" type="submit">Post</button>}
        </form>
      </div>
    </article>
  );
}

export default function HomePage() {
  const user = useSession((state) => state.user);
  const [posts, setPosts] = useState(initialPosts);
  const [activeStory, setActiveStory] = useState(null);
  const [draft, setDraft] = useState('');
  const [notice, setNotice] = useState('');
  const [postError, setPostError] = useState('');
  const [publishing, setPublishing] = useState(false);

  const updatePost = (id, update) => {
    setPosts((current) => current.map((post) => (post.id === id ? update(post) : post)));
  };

  const handleLike = (id) => updatePost(id, (post) => ({
    ...post,
    liked: !post.liked,
    likes: post.likes + (post.liked ? -1 : 1),
  }));

  const handleSave = (id) => updatePost(id, (post) => ({ ...post, saved: !post.saved }));

  const handleComment = (id, text) => {
    setNotice(`Comment added: “${text}”`);
    window.setTimeout(() => setNotice(''), 3000);
    updatePost(id, (post) => ({ ...post }));
  };

  const publishPost = async (event) => {
    event.preventDefault();
    const caption = draft.trim();
    if (!caption) return;
    setPublishing(true);
    setPostError('');
    try {
      const { data: draftPost } = await contentPostApi.post('/api/v1/posts', { caption });
      const { data } = await contentPostApi.post(
        `/api/v1/posts/${encodeURIComponent(draftPost.id)}/publish`,
      );
      setPosts((current) => [{
        id: data.id,
        name: user?.displayName ?? user?.handle ?? 'you',
        location: 'Your circle',
        avatar: 'photo-1534528741775-53994a69daeb',
        caption: data.caption,
        likes: 0,
        time: 'Just now',
        tone: 'blue',
      }, ...current]);
      setDraft('');
    } catch (error) {
      setPostError(
        error.response?.data?.detail
          ?? error.response?.data?.message
          ?? 'Your post could not be published. Please try again.',
      );
    } finally {
      setPublishing(false);
    }
  };

  return (
    <div className="home-page">
      <div className="home-feed-column">
        <section className="stories-card" aria-label="Stories">
          <div className="stories-scroll">
            {stories.map((story, index) => (
              <button
                className="story-item"
                type="button"
                key={story.name}
                onClick={() => setActiveStory(story)}
                aria-label={story.own ? 'Add to your story' : `View ${story.name}'s story`}
              >
                <span className={`story-avatar ${story.own ? 'own-story' : ''}`}>
                  <Avatar image={story.image} size="story" ring={!story.own} />
                  {story.own && <span className="story-add"><Plus size={13} /></span>}
                </span>
                <span>{story.own ? 'Your story' : story.name}</span>
              </button>
            ))}
          </div>
          <button
            className="stories-next"
            type="button"
            aria-label="See more stories"
            onClick={() => document.querySelector('.stories-scroll')?.scrollBy({ left: 260, behavior: 'smooth' })}
          >
            <Plus size={16} />
          </button>
        </section>

        <form className="quick-share-card" onSubmit={publishPost}>
          <Avatar image="photo-1534528741775-53994a69daeb" size="normal" />
          <label className="visually-hidden" htmlFor="quick-share">Share a moment</label>
          <input
            id="quick-share"
            value={draft}
            onChange={(event) => setDraft(event.target.value)}
            placeholder="Share a moment with your circle…"
            maxLength={500}
          />
          {draft.trim() && <button type="submit" disabled={publishing}>{publishing ? 'Sharing…' : 'Share'}</button>}
        </form>

        {postError && <p className="social-message error" role="alert">{postError}</p>}
        {notice && <p className="home-notice" role="status">{notice}</p>}
        <div className="feed-list">
          {posts.map((post) => (
            <PostCard
              key={post.id}
              post={post}
              onLike={handleLike}
              onSave={handleSave}
              onComment={handleComment}
            />
          ))}
        </div>
      </div>

      {activeStory && <StoryViewer story={activeStory} onClose={() => setActiveStory(null)} />}
    </div>
  );
}
