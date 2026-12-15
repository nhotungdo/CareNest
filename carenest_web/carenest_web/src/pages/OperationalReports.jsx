import { useCallback, useEffect, useState } from 'react';
import { Badge, Icon, PageHead } from '../components/ui.jsx';
import { carenestApi, getStoredSession } from '../data/api.js';
import { getAuthToken } from '../services/apiClient.js';

function BarRow({ label, value, max, color }) {
  const pct = max > 0 ? Math.min(100, Math.round((value / max) * 100)) : 0;
  return (
    <div style={{ marginBottom: 10 }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: 13, marginBottom: 4 }}>
        <span>{label}</span>
        <strong>{value}</strong>
      </div>
      <div style={{ height: 9, borderRadius: 99, background: '#f1f5f9', overflow: 'hidden' }}>
        <div style={{ width: `${pct}%`, height: '100%', background: color, borderRadius: 99 }} />
      </div>
    </div>
  );
}

export default function OperationalReports() {
  const [days, setDays] = useState(30);
  const [report, setReport] = useState(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');

  const isLive = Boolean(
    getAuthToken() || (getStoredSession()?.mode === 'live' && getStoredSession()?.token),
  );

  const loadReport = useCallback(async () => {
    if (!isLive) return;
    setLoading(true);
    setError('');
    try {
      const data = await carenestApi.getOperationalReport(days);
      setReport(data);
    } catch (err) {
      setError(err?.message || 'Không tải được báo cáo vận hành');
    } finally {
      setLoading(false);
    }
  }, [days, isLive]);

  useEffect(() => {
    loadReport();
  }, [loadReport]);

  const incidents = report?.incidents || {};
  const services = report?.services || {};
  const devices = report?.devices || {};
  const breakdown = Array.isArray(report?.elderBreakdown) ? report.elderBreakdown : [];
  const incidentTotal = Number(incidents.total || 0);

  return (
    <>
      <PageHead
        title="Báo cáo Vận hành & Chất lượng Dịch vụ (UC-39)"
        sub="Tổng hợp KPI sự cố, chất lượng Caregiver, thiết bị và hiệu suất theo người cao tuổi"
      >
        <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
          {[7, 30, 90].map((d) => (
            <button
              key={d}
              type="button"
              className={days === d ? 'btn primary' : 'btn soft'}
              onClick={() => setDays(d)}
            >
              {d} ngày
            </button>
          ))}
        </div>
      </PageHead>

      {!isLive && (
        <div className="card" style={{ padding: 14, marginBottom: 14, borderColor: '#fde68a', background: '#fffbeb', color: '#92400e' }}>
          Vui lòng đăng nhập tài khoản Manager/Admin ở chế độ Live để xem số liệu báo cáo thực tế từ Backend.
        </div>
      )}

      {error && (
        <div className="card" style={{ padding: 14, marginBottom: 14, borderColor: '#fecaca', background: '#fef2f2', color: '#b91c1c' }}>
          {error}
        </div>
      )}

      <div className="grid-4" style={{ marginBottom: 16 }}>
        <div className="card stat">
          <div>
            <small>Người cao tuổi</small>
            <strong>{report?.totalElders ?? 0}</strong>
            <small>Đang quản lý trên hệ thống</small>
          </div>
          <span className="square teal"><Icon name="elderly" /></span>
        </div>
        <div className="card stat">
          <div>
            <small>Sự cố ({days} ngày)</small>
            <strong>{incidents.total ?? 0}</strong>
            <small>Đã xử lý: {incidents.resolved ?? 0} · Đang mở: {incidents.open ?? 0}</small>
          </div>
          <span className="square orange"><Icon name="warning" /></span>
        </div>
        <div className="card stat">
          <div>
            <small>Dịch vụ &amp; Đánh giá</small>
            <strong>{services.avgRating ?? 0} ★</strong>
            <small>Hoàn thành {services.completed ?? 0}/{services.total ?? 0} · {services.feedbackCount ?? 0} đánh giá</small>
          </div>
          <span className="square green"><Icon name="reviews" /></span>
        </div>
        <div className="card stat">
          <div>
            <small>Thiết bị &amp; Lưu trữ</small>
            <strong>{devices.camerasOnline ?? 0}/{devices.camerasTotal ?? 0} Cam</strong>
            <small>Watch: {devices.watchesConnected ?? 0}/{devices.watchesTotal ?? 0} · {devices.recordingsCount ?? 0} clip</small>
          </div>
          <span className="square teal"><Icon name="devices" /></span>
        </div>
      </div>

      <div className="grid-2" style={{ marginBottom: 16 }}>
        <div className="card" style={{ padding: 18 }}>
          <h3 style={{ marginTop: 0 }}>Phân loại nguồn cảnh báo</h3>
          <BarRow label="Cam AI phát hiện đột quỵ / té ngã" value={Number(incidents.cameraStroke || 0)} max={incidentTotal} color="#dc2626" />
          <BarRow label="Đồng hồ vượt ngưỡng sinh hiệu" value={Number(incidents.watchVital || 0)} max={incidentTotal} color="#d97706" />
          <BarRow label="Người cao tuổi bấm SOS" value={Number(incidents.watchSos || 0)} max={incidentTotal} color="#0f766e" />
        </div>
        <div className="card" style={{ padding: 18 }}>
          <h3 style={{ marginTop: 0 }}>Chất lượng dịch vụ &amp; Sinh hiệu</h3>
          <BarRow label="Yêu cầu dịch vụ hoàn thành" value={Number(services.completed || 0)} max={Number(services.total || 0)} color="#16a34a" />
          <BarRow label="Yêu cầu dịch vụ đã hủy" value={Number(services.cancelled || 0)} max={Number(services.total || 0)} color="#94a3b8" />
          <div style={{ marginTop: 14, display: 'flex', gap: 10, flexWrap: 'wrap' }}>
            <Badge tone="teal">Tổng bản ghi sinh hiệu: {devices.vitalsCount ?? 0}</Badge>
            <Badge tone="green">Tổng clip Camera 30 ngày: {devices.recordingsCount ?? 0}</Badge>
          </div>
        </div>
      </div>

      <div className="card" style={{ padding: 18 }}>
        <h3 style={{ marginTop: 0 }}>Thống kê theo từng Người cao tuổi ({breakdown.length})</h3>
        <div style={{ overflowX: 'auto' }}>
          <table style={{ width: '100%', borderCollapse: 'collapse' }}>
            <thead>
              <tr>
                <th>Họ tên Người cao tuổi</th>
                <th>Số cảnh báo ({days} ngày)</th>
                <th>Lần đo sinh hiệu</th>
                <th>Dịch vụ đã đặt</th>
              </tr>
            </thead>
            <tbody>
              {breakdown.length === 0 ? (
                <tr>
                  <td colSpan={4} style={{ textAlign: 'center', color: 'var(--muted)' }}>
                    Chưa có dữ liệu thống kê.
                  </td>
                </tr>
              ) : (
                breakdown.map((row) => (
                  <tr key={row.elderId}>
                    <td><strong>{row.fullName}</strong></td>
                    <td>
                      <Badge tone={Number(row.alertCount) > 0 ? 'red' : 'green'}>
                        {row.alertCount ?? 0} cảnh báo
                      </Badge>
                    </td>
                    <td>{row.vitalCount ?? 0}</td>
                    <td>{row.serviceCount ?? 0}</td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>
    </>
  );
}
