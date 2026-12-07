import { Link } from 'react-router-dom';

export function ForbiddenPage() {
  return (
    <section className="card stack" style={{ maxWidth: 560, margin: '48px auto' }}>
      <p className="eyebrow">403 · Access denied</p>
      <h1>You don’t have access to this page</h1>
      <p className="muted">If you need access, ask an OpsDesk administrator to update your role.</p>
      <Link className="btn btn-primary" to="/dashboard">Back to dashboard</Link>
    </section>
  );
}
