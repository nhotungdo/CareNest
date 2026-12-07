export const Icon = ({ name, size = 18, className = '' }) => (
  <span className={`material-symbols-outlined ${className}`} style={{ fontSize: size }} aria-hidden="true">{name}</span>
);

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
      <p>{sub}</p>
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
