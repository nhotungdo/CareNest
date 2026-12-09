import { useEffect, useRef, useState } from "react";
import { useNavigate } from "react-router-dom";
import { requestWebLoginOtp, verifyWebLoginOtp } from "../api.js";
import logo from "../assets/logo.png";
import { Button, Icon } from "../components/ui.jsx";
import { useStore } from "../store.jsx";

const roles = {
  STAFF: "Staff trực camera",
  MANAGER: "Manager",
  ADMIN: "Admin",
};

const rolePaths = {
  STAFF: "/staff",
  MANAGER: "/manager",
  ADMIN: "/admin",
};

const PHONE_REGEX = /^0\d{9}$/;
const EMAIL_REGEX = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

const features = [
  [
    "videocam",
    "Staff · Trực Camera AI & Xử lý SOS",
    "Xem camera gia đình, xác minh cảnh báo và gọi cấp cứu 115",
  ],
  [
    "assignment_turned_in",
    "Manager · Duyệt hồ sơ & Phân công",
    "Phê duyệt Staff, Người chăm sóc, Family và phân công ca trực",
  ],
  [
    "admin_panel_settings",
    "Admin · Quản trị Web & Bảo trì Server",
    "Quản lý tài khoản, bảo trì API AI và ghi nhận Feedback",
  ],
];

export default function Login() {
  const navigate = useNavigate();
  const { session, setSession, notify } = useStore();
  const [role, setRole] = useState("STAFF");
  const [method, setMethod] = useState("phone");
  const [identifier, setIdentifier] = useState("");
  const [password, setPassword] = useState("");
  const [rememberMe, setRememberMe] = useState(false);
  const [show, setShow] = useState(false);
  const [loading, setLoading] = useState(false);
  const [message, setMessage] = useState("");

  // Trạng thái xác thực OTP ngẫu nhiên từ Terminal Visual Studio Code
  const [otpPending, setOtpPending] = useState(false);
  const [otpCode, setOtpCode] = useState("");
  const [otpError, setOtpError] = useState("");
  const [otpLoading, setOtpLoading] = useState(false);

  const inputRef = useRef(null);
  const otpInputRef = useRef(null);

  useEffect(() => {
    if (session?.role && rolePaths[session.role]) {
      navigate(rolePaths[session.role], { replace: true });
    }
  }, [session, navigate]);

  const switchMethod = (nextMethod) => {
    setMethod(nextMethod);
    setIdentifier("");
    setMessage("");
    setTimeout(() => inputRef.current?.focus(), 0);
  };

  const handleIdentifierChange = (raw) => {
    if (method === "phone") {
      // Chỉ cho phép nhập chữ số và giới hạn tối đa 10 chữ số
      setIdentifier(raw.replace(/\D/g, "").slice(0, 10));
    } else {
      setIdentifier(raw);
    }
  };

  const validateCredentialsInput = () => {
    const cleaned = identifier.trim();
    if (!cleaned || !password) {
      setMessage("Vui lòng nhập đầy đủ thông tin đăng nhập và mật khẩu.");
      return null;
    }
    if (method === "phone") {
      if (!PHONE_REGEX.test(cleaned)) {
        setMessage(
          "Số điện thoại phải bắt đầu bằng số 0 và gồm đúng 10 chữ số.",
        );
        return null;
      }
    } else if (!EMAIL_REGEX.test(cleaned)) {
      setMessage("Vui lòng nhập đúng định dạng địa chỉ Gmail / Email.");
      return null;
    }
    return cleaned;
  };

  const submit = async (e) => {
    e.preventDefault();
    const cleaned = validateCredentialsInput();
    if (!cleaned) return;

    setMessage("");
    setLoading(true);
    try {
      await requestWebLoginOtp({
        identifier: cleaned,
        password,
        accountType: role,
        loginMethod: method === "phone" ? "PHONE" : "EMAIL",
      });
      setOtpCode("");
      setOtpError("");
      setOtpPending(true);
      notify("Đã gửi mã OTP 6 số ");
      setTimeout(() => otpInputRef.current?.focus(), 50);
    } catch (err) {
      setMessage(err.message || "Thông tin đăng nhập không chính xác.");
    } finally {
      setLoading(false);
    }
  };

  const handleVerifyOtp = async (e) => {
    e.preventDefault();
    const cleanedOtp = otpCode.trim();
    if (!/^\d{6}$/.test(cleanedOtp)) {
      setOtpError("Vui lòng nhập đúng mã OTP gồm 6 chữ số.");
      return;
    }
    setOtpError("");
    setOtpLoading(true);
    try {
      const nextSession = await verifyWebLoginOtp({
        identifier: identifier.trim(),
        otpCode: cleanedOtp,
        accountType: role,
        loginMethod: method === "phone" ? "PHONE" : "EMAIL",
        rememberMe,
      });
      setOtpPending(false);
      setSession(nextSession, rememberMe);
      notify(`Xin chào ${nextSession.fullName}!`);
      navigate(rolePaths[nextSession.role] || "/staff", { replace: true });
    } catch (err) {
      setOtpError(err.message || "Mã OTP không chính xác hoặc đã hết hạn.");
    } finally {
      setOtpLoading(false);
    }
  };

  const handleResendOtp = async () => {
    setOtpError("");
    setOtpLoading(true);
    try {
      await requestWebLoginOtp({
        identifier: identifier.trim(),
        password,
        accountType: role,
        loginMethod: method === "phone" ? "PHONE" : "EMAIL",
      });
      setOtpCode("");
      notify("Đã tạo mã OTP 6 số mới trên Terminal Visual Studio Code.");
      setTimeout(() => otpInputRef.current?.focus(), 50);
    } catch (err) {
      setOtpError(err.message || "Không thể gửi lại mã OTP.");
    } finally {
      setOtpLoading(false);
    }
  };

  const handleContinueWithGmail = () => {
    switchMethod("gmail");
  };

  return (
    <div className="login-page">
      <div className="login-card">
        <section className="login-hero">
          <div className="hero-top">
            <span className="logo-box">
              <img src={logo} alt="CareNest" />
            </span>
            <span className="pill">
              <Icon name="shield_with_heart" size={15} />
              Nền tảng Web CareNest
            </span>
          </div>
          <h1>
            Nền tảng AI giám sát &<br />
            điều hành chăm sóc tại nhà
          </h1>
          <p>
            Tự động nhắc nhở & tâm sự qua Đồng hồ AI, trực Camera AI phát hiện
            té ngã – đột quỵ và điều phối dịch vụ hỗ trợ tại nhà.
          </p>
          <div className="features">
            {features.map(([icon, title, text]) => (
              <div className="feature" key={title}>
                <Icon name={icon} size={20} />
                <div>
                  <b>{title}</b>
                  <small>{text}</small>
                </div>
              </div>
            ))}
          </div>
        </section>

        <form className="login-form" onSubmit={submit}>
          <h2>Đăng nhập hệ thống</h2>
          <p className="muted">Chọn vai trò và phương thức đăng nhập của bạn</p>

          <span className="label">Vai trò truy cập Web</span>
          <div className="segment role">
            {Object.entries(roles).map(([k, v]) => (
              <button
                type="button"
                key={k}
                className={role === k ? "on" : ""}
                onClick={() => {
                  setRole(k);
                  setMessage("");
                }}
              >
                {v}
              </button>
            ))}
          </div>

          <div className="segment method">
            <button
              type="button"
              className={method === "phone" ? "on" : ""}
              onClick={() => switchMethod("phone")}
            >
              <Icon name="call" size={17} />
              Số điện thoại
            </button>
            <button
              type="button"
              className={method === "gmail" ? "on" : ""}
              onClick={() => switchMethod("gmail")}
            >
              <Icon name="mail" size={17} />
              Gmail
            </button>
          </div>

          <label className="label" htmlFor="uid">
            {method === "phone" ? "Số điện thoại" : "Địa chỉ Gmail"}
          </label>
          <div className="field">
            <Icon name={method === "phone" ? "call" : "mail"} />
            <input
              ref={inputRef}
              id="uid"
              type={method === "phone" ? "tel" : "email"}
              inputMode={method === "phone" ? "numeric" : "email"}
              maxLength={method === "phone" ? 10 : 120}
              autoComplete={method === "phone" ? "tel" : "email"}
              value={identifier}
              onChange={(e) => handleIdentifierChange(e.target.value)}
              placeholder={
                method === "phone" ? "0902000222" : "admin@eldercare.vn"
              }
            />
          </div>

          <label className="label" htmlFor="pwd">
            Mật khẩu
          </label>
          <div className="field">
            <Icon name="lock" />
            <input
              id="pwd"
              type={show ? "text" : "password"}
              autoComplete="current-password"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              placeholder="••••••••"
            />
            <button
              type="button"
              className="icon-btn"
              aria-label="Hiện mật khẩu"
              onClick={() => setShow(!show)}
            >
              <Icon name={show ? "visibility_off" : "visibility"} />
            </button>
          </div>

          <div className="row between">
            <label className="check">
              <input
                type="checkbox"
                checked={rememberMe}
                onChange={(e) => setRememberMe(e.target.checked)}
              />
              Ghi nhớ đăng nhập
            </label>
            <button
              type="button"
              className="link"
              onClick={() =>
                setMessage(
                  "Vui lòng liên hệ Admin hệ thống để khôi phục mật khẩu.",
                )
              }
            >
              Quên mật khẩu?
            </button>
          </div>

          {message && (
            <div className="form-msg" role="alert">
              {message}
            </div>
          )}

          <button
            type="submit"
            className="btn primary block big"
            disabled={loading}
          >
            {loading
              ? "Đang gửi mã OTP..."
              : `Đăng nhập với vai trò ${roles[role]}`}
          </button>

          <div className="divider">hoặc</div>

          <Button
            variant="outline"
            icon="mail"
            className="block big"
            onClick={handleContinueWithGmail}
          >
            Tiếp tục với tài khoản Gmail
          </Button>
        </form>
      </div>

      {otpPending && (
        <div
          className="overlay"
          onClick={() => !otpLoading && setOtpPending(false)}
        >
          <div
            className="modal"
            role="dialog"
            aria-modal="true"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="row between">
              <h3>Xác thực mã OTP đăng nhập</h3>
              <Icon name="verified_user" size={22} />
            </div>
            <div className="notice-banner">
              <Icon name="terminal" size={20} />
              <span>
                Mã OTP 6 số ngẫu nhiên cho <b>{identifier.trim()}</b> đã được in
                trực tiếp trên <b>Terminal của Visual Studio Code</b> (hiệu lực
                5 phút).
              </span>
            </div>

            <form className="form" onSubmit={handleVerifyOtp}>
              <label htmlFor="web-otp-input">
                Nhập mã OTP 6 chữ số
                <input
                  ref={otpInputRef}
                  id="web-otp-input"
                  type="text"
                  inputMode="numeric"
                  maxLength={6}
                  autoComplete="one-time-code"
                  value={otpCode}
                  onChange={(e) =>
                    setOtpCode(e.target.value.replace(/\D/g, "").slice(0, 6))
                  }
                  placeholder="Nhập 6 chữ số OTP..."
                  style={{
                    textAlign: "center",
                    letterSpacing: "6px",
                    fontWeight: 700,
                    fontSize: "18px",
                    height: "44px",
                  }}
                />
              </label>

              {otpError && (
                <div className="form-msg" role="alert">
                  {otpError}
                </div>
              )}

              <button
                type="submit"
                className="btn primary block big"
                disabled={otpLoading}
              >
                {otpLoading
                  ? "Đang xác minh OTP..."
                  : "Xác nhận OTP & Vào hệ thống"}
              </button>

              <div className="row between">
                <button
                  type="button"
                  className="link"
                  disabled={otpLoading}
                  onClick={handleResendOtp}
                >
                  Gửi lại mã OTP mới
                </button>
                <button
                  type="button"
                  className="link"
                  disabled={otpLoading}
                  onClick={() => setOtpPending(false)}
                >
                  Quay lại chỉnh thông tin
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
}
