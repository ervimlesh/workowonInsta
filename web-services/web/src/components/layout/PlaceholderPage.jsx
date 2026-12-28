import { ArrowRight, Sparkles } from 'lucide-react';

const descriptions = {
  Search: 'Discover people, conversations, and communities that feel like home.',
  Reels: 'Short videos from creators and communities you follow.',
  Messages: 'Your conversations and shared moments, all in one place.',
  Notifications: 'Updates about the people and communities in your circle.',
  Create: 'Share a photo, video, or thought with your community.',
  Communities: 'Find your people and explore communities across India.',
  'Page not found': 'We could not find the page you were looking for.',
};

export default function PlaceholderPage({ title }) {
  return (
    <section className="feature-page">
      <div className="feature-page-heading">
        <div>
          <p className="feature-eyebrow"><Sparkles size={14} /> YOUR COMMUNITY</p>
          <h1>{title}</h1>
          <p>{descriptions[title] ?? 'A comfortable space for everything happening in your community.'}</p>
        </div>
        <span className="feature-heading-art" aria-hidden="true"><Sparkles size={25} /></span>
      </div>

      <div className="feature-empty-card">
        <span className="feature-empty-icon"><Sparkles size={23} /></span>
        <h2>Good things are taking shape</h2>
        <p>This space is getting ready for you. Check back soon for updates.</p>
        <button type="button" onClick={() => window.history.back()}>
          Go back <ArrowRight size={15} />
        </button>
      </div>

      <div className="feature-tips">
        <h2>A little inspiration</h2>
        <div>
          <article><span>01</span><strong>Find your people</strong><p>Follow creators and connect with communities that share your interests.</p></article>
          <article><span>02</span><strong>Make it yours</strong><p>Share a moment, start a conversation, and build your own corner of the web.</p></article>
          <article><span>03</span><strong>Stay connected</strong><p>Your latest updates and conversations will find a home right here.</p></article>
        </div>
      </div>
    </section>
  );
}
