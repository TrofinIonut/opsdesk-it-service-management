import { NavLink, Outlet, useNavigate } from 'react-router-dom';
import { useState } from 'react';
import { useAuth } from '../auth/useAuth';
import { ProfileMenu } from '../components/ProfileMenu';

interface NavItem {
  to: string;
  label: string;
  icon: string;
  roles?: Array<'REQUESTER' | 'TECHNICIAN' | 'ADMIN'>;
}

const NAV: { section: string; items: NavItem[] }[] = [
  {
    section: 'Workspace',
    items: [
      { to: '/dashboard', label: 'Dashboard', icon: '◎' },
      { to: '/tickets',    label: 'Tickets',   icon: '✦' }
    ]
  },
  {
    section: 'Manage',
    items: [
      { to: '/assets',     label: 'Assets',     icon: '⚙', roles: ['TECHNICIAN', 'ADMIN'] },
      { to: '/users',      label: 'Users',      icon: '☺', roles: ['ADMIN'] },
      { to: '/categories', label: 'Categories', icon: '☷', roles: ['ADMIN'] }
    ]
  }
];

export function AppShell() {
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  const [busy, setBusy] = useState(false);

  async function onLogout() {
    setBusy(true);
    try { await logout(); } finally {
      setBusy(false);
      navigate('/login', { replace: true });
    }
  }

  return (
    <div className="app-shell">
      <aside className="app-sidebar" aria-label="Primary navigation">
        <div className="brand">
          <span className="brand-mark">O</span>
          <span>OpsDesk</span>
        </div>

        {NAV.map(group => (
          <div key={group.section}>
            <div className="nav-group">{group.section}</div>
            {group.items
              .filter(item => !item.roles || (user && item.roles.includes(user.role)))
              .map(item => (
                <NavLink
                  key={item.to}
                  to={item.to}
                  className={({ isActive }) => `nav-link${isActive ? ' active' : ''}`}
                >
                  <span aria-hidden>{item.icon}</span>
                  <span>{item.label}</span>
                </NavLink>
              ))}
          </div>
        ))}
      </aside>

      <header className="app-header">
        <div className="row">
          <strong>{pageTitle(window.location.pathname)}</strong>
        </div>
        <ProfileMenu onLogout={onLogout} busy={busy} />
      </header>

      <main className="app-main" id="main">
        <Outlet />
      </main>
    </div>
  );
}

function pageTitle(pathname: string): string {
  if (pathname.startsWith('/dashboard')) return 'Dashboard';
  if (pathname.startsWith('/tickets/new')) return 'New ticket';
  if (pathname.startsWith('/tickets/')) return 'Ticket details';
  if (pathname.startsWith('/tickets')) return 'Tickets';
  if (pathname.startsWith('/users')) return 'Users';
  if (pathname.startsWith('/categories')) return 'Categories';
  if (pathname.startsWith('/assets')) return 'Assets';
  if (pathname.startsWith('/profile')) return 'Profile';
  return 'OpsDesk';
}
