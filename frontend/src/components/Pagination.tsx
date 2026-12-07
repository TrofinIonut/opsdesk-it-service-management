interface PaginationProps {
  page: number;
  size: number;
  totalElements: number;
  onPageChange: (page: number) => void;
}

export function Pagination({ page, size, totalElements, onPageChange }: PaginationProps) {
  const totalPages = Math.max(1, Math.ceil(totalElements / size));
  const start = totalElements === 0 ? 0 : page * size + 1;
  const end = Math.min(totalElements, (page + 1) * size);
  return (
    <div className="pagination" role="navigation" aria-label="Pagination">
      <span className="muted" aria-live="polite">
        {totalElements === 0 ? 'No results' : `${start}–${end} of ${totalElements}`}
      </span>
      <button className="btn" disabled={page <= 0} onClick={() => onPageChange(page - 1)}>Previous</button>
      <span className="muted">Page {page + 1} of {totalPages}</span>
      <button className="btn" disabled={page >= totalPages - 1} onClick={() => onPageChange(page + 1)}>Next</button>
    </div>
  );
}
