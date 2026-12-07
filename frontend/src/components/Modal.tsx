import { useEffect, type ReactNode } from 'react';

export function Modal({
  open, title, onClose, children, footer
}: {
  open: boolean;
  title: string;
  onClose: () => void;
  children: ReactNode;
  footer?: ReactNode;
}) {
  useEffect(() => {
    function onEsc(e: KeyboardEvent) { if (e.key === 'Escape') onClose(); }
    if (open) document.addEventListener('keydown', onEsc);
    return () => document.removeEventListener('keydown', onEsc);
  }, [open, onClose]);

  if (!open) return null;

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-label={title}
      style={{
        position: 'fixed', inset: 0,
        background: 'rgba(15,23,42,0.4)',
        display: 'flex', alignItems: 'center', justifyContent: 'center',
        overflowY: 'auto',
        padding: 16, zIndex: 50
      }}
      onClick={(e) => { if (e.target === e.currentTarget) onClose(); }}
    >
      <div
        className="card"
        style={{ width: '100%', maxWidth: 480, maxHeight: 'calc(100vh - 32px)', overflowY: 'auto' }}
        onClick={e => e.stopPropagation()}
      >
        <div className="card-title">
          <h2 style={{ margin: 0 }}>{title}</h2>
          <button className="btn btn-ghost" aria-label="Close" onClick={onClose}>✕</button>
        </div>
        <div>{children}</div>
        {footer && (
          <>
            <div className="divider" />
            <div className="row end">{footer}</div>
          </>
        )}
      </div>
    </div>
  );
}
