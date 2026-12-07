interface BarItem {
  name: string;
  value: number;
}

export function BarChart({ items, label }: { items: BarItem[]; label?: string }) {
  if (!items || items.length === 0) {
    return <div className="empty">No data to display.</div>;
  }
  const max = Math.max(...items.map(i => i.value), 1);
  return (
    <div>
      {label && <p className="muted" style={{ marginBottom: 8 }}>{label}</p>}
      <div className="barchart" role="img" aria-label={label ?? 'Bar chart'}>
        {items.map(it => (
          <div className="row-bar" key={it.name}>
            <div className="bar-label" title={it.name}>{it.name}</div>
            <div className="bar-track"><div className="bar-fill" style={{ width: `${(it.value / max) * 100}%` }} /></div>
            <div className="bar-value">{it.value}</div>
          </div>
        ))}
      </div>
    </div>
  );
}
