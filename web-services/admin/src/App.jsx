const sections = ['Overview', 'Users', 'Communities', 'Content'];

export default function App() {
  return (
    <main className="dashboard">
      <aside className="sidebar">
        <p className="brand">workowonInsta</p>
        <p className="role">ADMIN</p>
        <nav aria-label="Admin navigation">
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
            <p className="eyebrow">WORKSPACE</p>
            <h1>Admin dashboard</h1>
          </div>
          <span className="badge">Development scaffold</span>
        </header>
        <section className="welcome">
          <h2>Workspace overview</h2>
          <p>Manage users, communities, and content for your organization.</p>
        </section>
        <div className="cards">
          {sections.slice(1).map((section) => (
            <article className="card" key={section}>
              <h2>{section}</h2>
              <p>Ready to connect to workspace services.</p>
            </article>
          ))}
        </div>
      </section>
    </main>
  );
}
