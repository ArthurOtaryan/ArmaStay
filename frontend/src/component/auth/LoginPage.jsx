import React, { useState } from "react";
import { useNavigate, useLocation, Link } from "react-router-dom";
import ApiService from "../../service/ApiService";
import { announceFavorite, takeFavoriteIntent } from "../../service/favoriteIntent";
import { BRAND_NAME } from "../../branding";
import { COPY } from "../../constants/uiCopy";
import { useUiLocale } from "../../context/UiLocaleContext";
import '../../styles/LoginPage.css';

function loginErrorText(message, t) {
  if (!message) {
    return t(COPY.auth.failed);
  }
  if (message.includes('Too many login')) {
    return t(COPY.auth.tooManyLogins);
  }
  if (message.includes('Invalid email or password') || message.includes('Bad credentials')) {
    return t(COPY.auth.wrongPassword);
  }
  return message;
}

function LoginPage() {
  const { t } = useUiLocale();
  const location = useLocation();
  const defaultLoginAs = location.state?.from?.pathname?.startsWith('/landlord') ? 'LANDLORD' : 'USER';
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [loginAs, setLoginAs] = useState(defaultLoginAs);
  const [error, setError] = useState('');
  const navigate = useNavigate();

  const from = location.state?.from?.pathname;

  const handleSubmit = async (e) => {
    e.preventDefault();

    if (!email || !password) {
      setError(t(COPY.auth.fillAll));
      return;
    }

    try {
      const response = await ApiService.loginUser({email, password, loginAs});
      if (response.statusCode === 200) {
        // loginUser already kept the role; the session itself is the httpOnly cookie.
        // Taken even when it is not used: only the sign-in right after the tap may save that place.
        const intent = takeFavoriteIntent();
        const wantsToSave = intent && response.role === 'USER';
        let saved = false;
        if (wantsToSave) {
          try {
            await ApiService.addFavorite(intent.roomId);
            saved = true;
          } catch (favoriteError) {
            // The sign-in itself worked; the notice below says that the place was not saved.
          }
        }
        const fallback = (wantsToSave && intent.path) || ApiService.homePathForRole(response.role);
        const destination = from && from !== '/login' && from !== '/register' ? from : fallback;
        // keep the query (e.g. a planned route /route?legs=…) when sending the guest back
        const search = destination === from ? (location.state?.from?.search || '') : '';
        navigate(destination + search, { replace: true });
        if (wantsToSave) {
          announceFavorite(saved);
        }
      } else {
        setError(loginErrorText(response.message, t));
      }
    } catch (error) {
      setError(loginErrorText(error.response?.data?.message || error.message, t));
    }
  };

  return (
      <div className="login-container">
        <div className="login-card">
          <div className="login-header">
            <h2>{t(COPY.auth.welcome)} {BRAND_NAME}</h2>
            <p>
              {loginAs === 'LANDLORD' ? t(COPY.auth.hostLead) : t(COPY.auth.guestLead)}
            </p>
          </div>

          {error && (
              <div className="auth-alert auth-alert-error">
                {error}
              </div>
          )}

          <form onSubmit={handleSubmit} className="login-form">
            <div className="role-choice">
              <button
                  type="button"
                  className={`role-choice-card ${loginAs === 'USER' ? 'selected' : ''}`}
                  onClick={() => setLoginAs('USER')}
              >
                <strong>{t(COPY.common.guest)}</strong>
                <span>{t(COPY.auth.guestBook)}</span>
              </button>
              <button
                  type="button"
                  className={`role-choice-card ${loginAs === 'LANDLORD' ? 'selected' : ''}`}
                  onClick={() => setLoginAs('LANDLORD')}
              >
                <strong>{t(COPY.common.host)}</strong>
                <span>{t(COPY.auth.hostManage)}</span>
              </button>
            </div>

            <div className="form-group">
              <input
                  id="email"
                  type="email"
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                  placeholder={t(COPY.auth.email)}
                  required
                  className="modern-input"
              />
            </div>

            <div className="form-group">
              <input
                  id="password"
                  type="password"
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  placeholder={t(COPY.auth.password)}
                  required
                  className="modern-input"
              />
            </div>

            <div className="forgot-password">
              <Link to="/forgot-password">{t(COPY.auth.forgot)}</Link>
            </div>

            <button type="submit" className="login-button">
              {loginAs === 'LANDLORD' ? t(COPY.auth.signHost) : t(COPY.auth.signGuest)}
            </button>
          </form>

          <div className="login-footer">
            <span>{t(COPY.auth.noAccount)}</span>
            <Link to="/register">{t(COPY.nav.register)}</Link>
          </div>
        </div>
      </div>
  );
}

export default LoginPage;
