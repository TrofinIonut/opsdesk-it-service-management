import { useEffect, useState } from 'react';
import { registerToastSink, type ToastTone } from './toastBus';

type Toast = { id: number; tone: ToastTone; message: string };

export function ToastHost() {
  const [toasts, setToasts] = useState<Toast[]>([]);
  useEffect(() => {
    registerToastSink((t) => {
      const id = Date.now() + Math.random();
      setToasts(curr => [...curr, { id, ...t }]);
      setTimeout(() => setToasts(curr => curr.filter(x => x.id !== id)), 4000);
    });
    return () => { registerToastSink(null); };
  }, []);

  return (
    <div
      aria-live="polite"
      aria-atomic="true"
      style={{ position: 'fixed', bottom: 20, right: 20, display: 'flex', flexDirection: 'column', gap: 8, zIndex: 80 }}
    >
      {toasts.map(t => (
        <div key={t.id} className={`alert alert-${t.tone === 'info' ? 'info' : t.tone}`} role="status" style={{ minWidth: 220 }}>
          {t.message}
        </div>
      ))}
    </div>
  );
}
