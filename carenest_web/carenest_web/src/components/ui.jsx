export const Icon = ({ name, size = 18, className = '' }) => (
  <span className={`material-symbols-outlined ${className}`} style={{ fontSize: size }} aria-hidden="true">{name}</span>
);

function buildGoogleMapsSearchUrl(address) {
  const clean = String(address || '').trim();
  if (!clean || clean === '—' || clean === 'Chưa cập nhật' || clean === 'Chưa cập nhật địa chỉ') {
    return '';
  }
  return `https://www.google.com/maps/search/?api=1&query=${encodeURIComponent(clean)}`;
}

export const GoogleMapLink = ({ address, label = 'Map', className = '' }) => {
  const url = buildGoogleMapsSearchUrl(address);
  if (!url) {
    return (
      <span
        className={`map-pin-btn disabled ${className}`}
        title="Nhập địa chỉ nhà để mở tìm kiếm trên Google Maps"
        aria-disabled="true"
      >
        <Icon name="location_on" size={14} />
        {label && <span>{label}</span>}
      </span>
    );
  }
  return (
    <a
      href={url}
      target="_blank"
      rel="noopener noreferrer"
      className={`map-pin-btn ${className}`}
      title={`Mở Google Maps tìm kiếm: ${String(address).trim()}`}
      aria-label={`Mở Google Maps tìm kiếm địa chỉ ${String(address).trim()}`}
      onClick={(e) => e.stopPropagation()}
    >
      <Icon name="location_on" size={14} />
      {label && <span>{label}</span>}
    </a>
  );
};

export const Badge = ({ tone = 'teal', children }) => <span className={`badge ${tone}`}>{children}</span>;

export const Button = ({ variant = 'soft', icon, children, className = '', ...props }) => (
  <button type="button" className={`btn ${variant} ${className}`} {...props}>
    {icon && <Icon name={icon} size={16} />}
    {children}
  </button>
);

export const Tabs = ({ items, value, onChange }) => (
  <div className="tabs">
    {items.map(([key, label]) => (
      <button type="button" key={key} className={value === key ? 'on' : ''} onClick={() => onChange(key)}>{label}</button>
    ))}
  </div>
);

export const PageHead = ({ title, sub, children }) => (
  <div className="page-head">
    <div>
      <h1>{title}</h1>
      {sub && <p>{sub}</p>}
    </div>
    {children}
  </div>
);

export const Avatar = ({ letter, tone = 'teal', src, size = 40 }) =>
  src ? <img className="avatar" src={src} alt="" style={{ width: size, height: size }} />
    : <span className={`avatar ${tone}`} style={{ width: size, height: size }}>{letter}</span>;

export const Table = ({ head, children, empty }) => (
  <div className="table-wrap">
    <table>
      <thead><tr>{head.map((h) => <th key={h}>{h}</th>)}</tr></thead>
      <tbody>
        {children.length ? children : <tr><td colSpan={head.length} className="empty">{empty || 'Không có dữ liệu phù hợp.'}</td></tr>}
      </tbody>
    </table>
  </div>
);

export const Pagination = ({
  page,
  pageSize,
  totalItems,
  onPageChange,
  onPageSizeChange,
  pageSizeOptions = [5, 10, 20],
  label = 'bản ghi',
}) => {
  const totalPages = Math.max(1, Math.ceil(totalItems / pageSize));
  const safePage = Math.min(Math.max(1, page), totalPages);
  const start = totalItems === 0 ? 0 : (safePage - 1) * pageSize + 1;
  const end = Math.min(safePage * pageSize, totalItems);

  const pages = [];
  for (let p = 1; p <= totalPages; p += 1) {
    if (p === 1 || p === totalPages || Math.abs(p - safePage) <= 1) {
      pages.push(p);
    } else if (pages[pages.length - 1] !== '...') {
      pages.push('...');
    }
  }

  return (
    <div className="pagination">
      <div className="pagination-info">
        <span>
          Hiển thị <b>{start}–{end}</b> / <b>{totalItems}</b> {label}
        </span>
        {onPageSizeChange && (
          <select
            className="compact-select"
            value={pageSize}
            onChange={(e) => {
              onPageSizeChange(Number(e.target.value));
              onPageChange(1);
            }}
            aria-label="Số dòng mỗi trang"
          >
            {pageSizeOptions.map((opt) => (
              <option key={opt} value={opt}>{opt} / trang</option>
            ))}
          </select>
        )}
      </div>

      <div className="pagination-controls">
        <button
          type="button"
          className="page-btn"
          disabled={safePage <= 1}
          onClick={() => onPageChange(safePage - 1)}
        >
          <Icon name="chevron_left" size={16} />
          Trước
        </button>

        {pages.map((p, idx) =>
          p === '...' ? (
            <span className="page-ellipsis" key={`dots-${idx}`}>…</span>
          ) : (
            <button
              type="button"
              key={p}
              className={`page-btn num ${p === safePage ? 'on' : ''}`}
              onClick={() => onPageChange(p)}
              aria-current={p === safePage ? 'page' : undefined}
            >
              {p}
            </button>
          )
        )}

        <button
          type="button"
          className="page-btn"
          disabled={safePage >= totalPages}
          onClick={() => onPageChange(safePage + 1)}
        >
          Sau
          <Icon name="chevron_right" size={16} />
        </button>
      </div>
    </div>
  );
};
