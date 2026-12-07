import { Link } from 'react-router-dom';
import { Badge, Icon } from '../components/ui.jsx';

// Dùng chung cho trang chính Manager và Admin
export function Overview({ tag, tagTone, title, text, side, stats, panels }) {
  return (
    <>
      <section className="card hero">
        <div>
          <Badge tone={tagTone}>{tag}</Badge>
          <h1>{title}</h1>
          <p>{text}</p>
        </div>
        <div className="hero-side"><small>{side[0]}</small><strong>{side[1]}</strong><small className={side[3]}>{side[2]}</small></div>
      </section>
      <div className="grid-4">
        {stats.map(([label, value, note, icon, tone, valueClass, noteClass]) => (
          <div className="card stat" key={label}>
            <div><small>{label}</small><strong className={valueClass}>{value}</strong><small className={noteClass}>{note}</small></div>
            <span className={`square lg ${tone}`}><Icon name={icon} size={22} /></span>
          </div>
        ))}
      </div>
      <div className="grid-3">
        {panels.map((p) => (
          <section className="card panel" key={p.title}>
            <div className="card-head"><h2><Icon name={p.icon} size={20} />{p.title}</h2><Badge tone={p.tone}>{p.badge}</Badge></div>
            {p.rows.map(([k, v, cls]) => <div className="line-item" key={k}><span>{k}</span><b className={cls}>{v}</b></div>)}
            <Link className="go" to={p.to}>{p.link}<Icon name="arrow_forward" /></Link>
          </section>
        ))}
      </div>
    </>
  );
}
