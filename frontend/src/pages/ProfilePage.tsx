import { useState, type FormEvent } from 'react';
import { useMutation } from '@tanstack/react-query';
import { useAuth } from '../auth/useAuth';
import { apiPost, apiPut } from '../api/client';
import { pushToast } from '../components/toastBus';

export function ProfilePage() {
  const { user, refresh } = useAuth();
  const [fullName, setFullName] = useState(user?.fullName ?? '');
  const [email, setEmail] = useState(user?.email ?? '');
  const [profileError, setProfileError] = useState<string | null>(null);
  const [currentPassword, setCurrentPassword] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [error, setError] = useState<string | null>(null);

  const changePassword = useMutation({
    mutationFn: () => apiPost('/api/users/me/password', { currentPassword, newPassword }),
    onSuccess: () => {
      setCurrentPassword('');
      setNewPassword('');
      setConfirmPassword('');
      setError(null);
      pushToast('Password changed.', 'success');
    },
    onError: (cause) => setError((cause as Error).message)
  });

  const saveProfile = useMutation({
    mutationFn: () => apiPut('/api/auth/profile', { fullName: fullName.trim(), email: email.trim() }),
    onSuccess: async () => {
      setProfileError(null);
      await refresh();
      pushToast('Profile updated.', 'success');
    },
    onError: cause => setProfileError((cause as Error).message)
  });

  if (!user) return null;

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setError(null);
    if (newPassword !== confirmPassword) {
      setError('The new passwords do not match.');
      return;
    }
    changePassword.mutate();
  }

  return (
    <div className="stack">
      <div className="page-header">
        <div>
          <h1>Profile</h1>
          <p className="muted">Your OpsDesk account details and password.</p>
        </div>
      </div>

      <form className="card stack" aria-labelledby="profile-details-title" onSubmit={event => {
        event.preventDefault();
        setProfileError(null);
        saveProfile.mutate();
      }}>
        <div>
          <h2 id="profile-details-title">Account details</h2>
          <p className="muted">Update your name and email address.</p>
        </div>
        {profileError && <div className="form-error" role="alert">{profileError}</div>}
        <div className="form">
          <div className="field">
            <label htmlFor="profile-name">Name</label>
            <input id="profile-name" autoComplete="name" value={fullName}
              onChange={event => setFullName(event.target.value)} maxLength={120} required />
          </div>
          <div className="field">
            <label htmlFor="profile-email">Email</label>
            <input id="profile-email" type="email" autoComplete="email" value={email}
              onChange={event => setEmail(event.target.value)} maxLength={180} required />
          </div>
        </div>
        <dl style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(180px, 1fr))', gap: 16, margin: 0 }}>
          <div><dt>Role</dt><dd>{user.role}</dd></div>
          <div><dt>Account status</dt><dd>{user.active ? 'Active' : 'Inactive'}</dd></div>
        </dl>
        <div>
          <button className="btn btn-primary" type="submit"
            disabled={!fullName.trim() || !email.trim() || saveProfile.isPending}>
            {saveProfile.isPending ? 'Saving…' : 'Save profile'}
          </button>
        </div>
      </form>

      <form className="card stack" onSubmit={submit} aria-labelledby="password-title">
        <div>
          <h2 id="password-title">Change password</h2>
          <p className="muted">Use at least 8 characters, including a letter and a number.</p>
        </div>
        {error && <div className="form-error" role="alert">{error}</div>}
        <div className="field">
          <label htmlFor="current-password">Current password</label>
          <input id="current-password" type="password" autoComplete="current-password"
            value={currentPassword} onChange={event => setCurrentPassword(event.target.value)} required />
        </div>
        <div className="field">
          <label htmlFor="new-password">New password</label>
          <input id="new-password" type="password" autoComplete="new-password"
            value={newPassword} onChange={event => setNewPassword(event.target.value)} minLength={8} required />
        </div>
        <div className="field">
          <label htmlFor="confirm-password">Confirm new password</label>
          <input id="confirm-password" type="password" autoComplete="new-password"
            value={confirmPassword} onChange={event => setConfirmPassword(event.target.value)} minLength={8} required />
        </div>
        <div>
          <button className="btn btn-primary" type="submit"
            disabled={!currentPassword || !newPassword || !confirmPassword || changePassword.isPending}>
            {changePassword.isPending ? 'Saving…' : 'Change password'}
          </button>
        </div>
      </form>
    </div>
  );
}
