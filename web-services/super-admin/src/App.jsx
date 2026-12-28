const sections = ['Platform overview', 'Organizations', 'Service health', 'Access control'];

export default function App() {
  return (
    <main className="dashboard">
      <aside className="sidebar">
        <p className="brand">workowonInsta</p>
        <p className="role">SUPER ADMIN</p>
        <nav aria-label="Super admin navigation">
          {sections.map((section, index) => (
            <a className={index === 0 ? 'selected' : ''} href={`#${index}`} key={section}>
              {section}
            </a>
          ))}
        </nav>
      </aside>
      <section className="content">
        <header>
          <div>
            <p className="eyebrow">PLATFORM CONTROL</p>
            <h1>Super Admin</h1>
          </div>
          <span className="badge">Development scaffold</span>
        </header>
        <section className="welcome">
          <h2>Platform overview</h2>
          <p>Connect platform-wide operations and service health to their APIs here.</p>
        </section>
        <div className="cards">
          {sections.slice(1).map((section) => (
            <article className="card" key={section}>
              <h2>{section}</h2>
              <p>Ready to connect to platform services.</p>
            </article>
          ))}
        </div>
      </section>
    </main>
  );
}
