import { useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '../auth/useAuth';

export function ProfileMenu({ onLogout, busy }: { onLogout: () => void; busy: boolean }) {
  const { user } = useAuth();
  const [open, setOpen] = useState(false);
  const menuRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    function onDoc(e: MouseEvent) {
      if (!menuRef.current?.contains(e.target as Node)) setOpen(false);
    }
    document.addEventListener('mousedown', onDoc);
    return () => document.removeEventListener('mousedown', onDoc);
  }, []);

  if (!user) return null;
  const initials = user.fullName.split(' ').map(p => p[0]).slice(0, 2).join('').toUpperCase();

  return (
    <div className="profile-menu" ref={menuRef}>
      <button
        type="button"
        aria-haspopup="menu"
        aria-expanded={open}
        onClick={() => setOpen(v => !v)}
      >
        <span
          aria-hidden
          style={{
            width: 24, height: 24, borderRadius: '50%',
            background: 'var(--color-accent)', color: 'white',
            display: 'inline-flex', alignItems: 'center', justifyContent: 'center',
            fontWeight: 700, marginRight: 8, fontSize: 11
          }}
        >
          {initials}
        </span>
        {user.fullName} <span aria-hidden>▾</span>
      </button>
      {open && (
        <div role="menu" className="dropdown">
          <Link role="menuitem" to="/profile" onClick={() => setOpen(false)}>Profile</Link>
          <button
            role="menuitem"
            type="button"
            onClick={onLogout}
            disabled={busy}
          >
            {busy ? 'Signing out…' : 'Sign out'}
          </button>
        </div>
      )}
    </div>
  );
}
