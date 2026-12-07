import { useEffect, useState } from 'react';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { useNavigate, useLocation, Navigate } from 'react-router-dom';
import { useAuth } from '../auth/useAuth';
import { ApiError } from '../api/client';

const loginSchema = z.object({
  email: z.string().email('Enter a valid email address'),
  password: z.string().min(1, 'Password is required')
});
type LoginForm = z.infer<typeof loginSchema>;

export function LoginPage() {
  const { user, loading, login } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const from = (location.state as { from?: string } | null)?.from ?? '/dashboard';
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const { register, handleSubmit, formState: { errors } } = useForm<LoginForm>({
    resolver: zodResolver(loginSchema),
    defaultValues: { email: '', password: '' }
  });

  useEffect(() => { document.title = 'Sign in — OpsDesk'; }, []);

  if (loading) return null;
  if (user) return <Navigate to={from} replace />;

  async function onSubmit(values: LoginForm) {
    setError(null);
    setSubmitting(true);
    try {
      await login(values.email, values.password);
      navigate(from, { replace: true });
    } catch (e) {
      if (e instanceof ApiError) setError(e.message);
      else setError('Unable to sign in. Please try again.');
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="auth-shell">
      <div className="auth-side">
        <div>
          <div className="brand" style={{ color: 'white' }}>
            <span className="brand-mark">O</span> OpsDesk
          </div>
          <h1>IT service management for small teams</h1>
          <p className="muted" style={{ color: '#C7D2FE' }}>
            Track tickets, route work to the right technician and keep an
            auditable history of every change.
          </p>
        </div>
        <ul>
          <li>Role-based access for requesters, technicians and admins</li>
          <li>Structured comments and activity history</li>
          <li>Dashboard metrics computed from live data</li>
        </ul>
      </div>

      <div className="auth-form-wrap">
        <form className="auth-form" onSubmit={handleSubmit(onSubmit)} noValidate aria-labelledby="signin-title">
          <h2 id="signin-title">Sign in</h2>
          <p className="muted">Use your work email and password.</p>

          {error && <div className="form-error" role="alert">{error}</div>}

          <div className="field">
            <label htmlFor="email">Email</label>
            <input
              id="email"
              type="email"
              autoComplete="username"
              aria-invalid={!!errors.email}
              aria-describedby={errors.email ? 'email-err' : undefined}
              {...register('email')}
            />
            {errors.email && <span className="field-error" id="email-err">{errors.email.message}</span>}
          </div>

          <div className="field">
            <label htmlFor="password">Password</label>
            <input
              id="password"
              type="password"
              autoComplete="current-password"
              aria-invalid={!!errors.password}
              aria-describedby={errors.password ? 'password-err' : undefined}
              {...register('password')}
            />
            {errors.password && <span className="field-error" id="password-err">{errors.password.message}</span>}
          </div>

          <button className="btn btn-primary" type="submit" disabled={submitting} style={{ marginTop: 8 }}>
            {submitting ? 'Signing in…' : 'Sign in'}
          </button>

          {import.meta.env.DEV && (
            <details style={{ marginTop: 16 }}>
              <summary className="muted" style={{ cursor: 'pointer' }}>Demo accounts</summary>
              <div style={{ marginTop: 8, fontSize: 12 }} className="muted">
                <div><span className="kbd">admin@opsdesk.local</span> / <span className="kbd">Admin!Pass1234</span> — administrator</div>
                <div><span className="kbd">tech@opsdesk.local</span> / <span className="kbd">Tech!Pass1234</span> — technician</div>
                <div><span className="kbd">user@opsdesk.local</span> / <span className="kbd">User!Pass1234</span> — requester</div>
              </div>
            </details>
          )}
        </form>
      </div>
    </div>
  );
}
