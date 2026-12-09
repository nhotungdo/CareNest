import { Button, Icon } from './ui.jsx';

export function ElderSelectorBar({ elders, selectedElderId, onChangeElder, isLive, loading, onRefresh, subtitle }) {
  return (
    <section className="card elder-bar">
      <div className="row between wrap">
        <div className="row">
          <span className="square teal"><Icon name="elderly" size={22} /></span>
          <div>
            <b>Hồ sơ Người cao tuổi</b>
            <small>{subtitle}</small>
          </div>
        </div>
        <div className="row">
          <select
            aria-label="Chọn hồ sơ người cao tuổi"
            value={selectedElderId}
            onChange={(e) => onChangeElder(e.target.value)}
            style={{ minWidth: 260 }}
          >
            {elders.map((el) => (
              <option key={el.id} value={el.id}>{el.fullName} ({el.profileStatus})</option>
            ))}
          </select>
          {isLive && (
            <Button variant="soft" icon="refresh" onClick={onRefresh} disabled={loading}>Làm mới</Button>
          )}
        </div>
      </div>
    </section>
  );
}
