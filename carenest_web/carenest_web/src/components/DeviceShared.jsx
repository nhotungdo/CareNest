import { Button, GoogleMapLink, Icon } from './ui.jsx';

export function ElderSelectorBar({ elders, selectedElderId, onChangeElder, isLive, loading, onRefresh, subtitle }) {
  const active = (elders || []).find((el) => el.id === selectedElderId);
  return (
    <section className="card elder-bar">
      <div className="row between wrap">
        <div className="row">
          <span className="square teal"><Icon name="elderly" size={22} /></span>
          <div>
            <b>Hồ sơ Người cao tuổi</b>
            <small>{subtitle}</small>
            {active?.homeAddress && (
              <div className="addr-inline" style={{ marginTop: 3 }}>
                <small className="dark">Địa chỉ: {active.homeAddress}</small>
                <GoogleMapLink address={active.homeAddress} label="Map" />
              </div>
            )}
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
