import { Link } from 'react-router-dom';

export function NotFoundPage() {
  return (
    <main style={{ minHeight: '100vh', display: 'grid', placeItems: 'center', padding: 16 }}>
      <section className="card stack" style={{ width: 'min(100%, 480px)' }}>
        <p className="eyebrow">404 · Page not found</p>
        <h1>This page isn’t here</h1>
        <p className="muted">The address may be out of date or the page may have moved.</p>
        <Link className="btn btn-primary" to="/dashboard">Go to dashboard</Link>
      </section>
    </main>
  );
}
