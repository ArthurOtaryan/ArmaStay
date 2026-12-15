import React, { useState } from 'react';
import { useNavigate, Link } from 'react-router-dom';
import ApiService from '../../service/ApiService';
import { COPY } from '../../constants/uiCopy';
import { useUiLocale } from '../../context/UiLocaleContext';
import '../../styles/LoginPage.css';

const ForgotPasswordPage = () => {
    const { t } = useUiLocale();
    const [email, setEmail] = useState('');
    const [verificationCode, setVerificationCode] = useState('');
    const [newPassword, setNewPassword] = useState('');
    const [confirmPassword, setConfirmPassword] = useState('');
    const [step, setStep] = useState(1);
    const [error, setError] = useState('');
    const [success, setSuccess] = useState('');
    const navigate = useNavigate();

    const handleSendCode = async (e) => {
        e.preventDefault();
        if (!email) {
            setError(t(COPY.auth.enterEmail));
            return;
        }

        try {
            const response = await ApiService.sendPasswordResetCode(email);
            if (response.statusCode === 200) {
                setSuccess(t(COPY.auth.codeSent));
                setError('');
                setStep(2);
            }
        } catch (error) {
            setError(error.response?.data?.message || t(COPY.auth.sendFailed));
            setSuccess('');
        }
    };

    const handleVerifyCode = async (e) => {
        e.preventDefault();
        if (!verificationCode) {
            setError(t(COPY.auth.enterCode));
            return;
        }

        try {
            const response = await ApiService.verifyPasswordResetCode(email, verificationCode);
            if (response.statusCode === 200) {
                setSuccess(t(COPY.auth.codeOk));
                setError('');
                setStep(3);
            }
        } catch (error) {
            setError(error.response?.data?.message || t(COPY.auth.codeBad));
            setSuccess('');
        }
    };

    const handleResetPassword = async (e) => {
        e.preventDefault();
        if (!newPassword || !confirmPassword) {
            setError(t(COPY.auth.fillAll));
            return;
        }
        if (newPassword !== confirmPassword) {
            setError(t(COPY.auth.mismatch));
            return;
        }
        if (newPassword.length < 8) {
            setError(t(COPY.auth.passwordShort));
            return;
        }

        try {
            const response = await ApiService.resetPassword(email, verificationCode, newPassword);
            if (response.statusCode === 200) {
                setSuccess(t(COPY.auth.resetOk));
                setError('');
                setTimeout(() => {
                    navigate('/login');
                }, 2000);
            }
        } catch (error) {
            setError(error.response?.data?.message || t(COPY.auth.resetFailed));
            setSuccess('');
        }
    };

    const stepLead = step === 1 ? t(COPY.auth.resetStep1) : step === 2 ? t(COPY.auth.resetStep2) : t(COPY.auth.resetStep3);

    return (
        <div className="login-container">
            <div className="login-card">
                <div className="login-header">
                    <h2>{t(COPY.auth.resetTitle)}</h2>
                    <p>{stepLead}</p>
                </div>

                {error && (
                    <div className="auth-alert auth-alert-error">
                        {error}
                    </div>
                )}

                {success && (
                    <div className="auth-alert auth-alert-success">
                        {success}
                    </div>
                )}

                {step === 1 && (
                    <form onSubmit={handleSendCode} className="login-form">
                        <div className="form-group">
                            <input
                                type="email"
                                value={email}
                                onChange={(e) => setEmail(e.target.value)}
                                placeholder={t(COPY.auth.emailPlaceholder)}
                                required
                                className="modern-input"
                            />
                        </div>
                        <button type="submit" className="login-button">
                            {t(COPY.auth.sendCode)}
                        </button>
                    </form>
                )}

                {step === 2 && (
                    <form onSubmit={handleVerifyCode} className="login-form">
                        <div className="form-group">
                            <input
                                type="text"
                                value={verificationCode}
                                onChange={(e) => setVerificationCode(e.target.value)}
                                placeholder={t(COPY.auth.codePlaceholder)}
                                required
                                className="modern-input"
                            />
                        </div>
                        <button type="submit" className="login-button">
                            {t(COPY.auth.verifyCode)}
                        </button>
                    </form>
                )}

                {step === 3 && (
                    <form onSubmit={handleResetPassword} className="login-form">
                        <div className="form-group">
                            <input
                                type="password"
                                value={newPassword}
                                onChange={(e) => setNewPassword(e.target.value)}
                                placeholder={t(COPY.auth.newPassword)}
                                required
                                className="modern-input"
                            />
                        </div>
                        <div className="form-group">
                            <input
                                type="password"
                                value={confirmPassword}
                                onChange={(e) => setConfirmPassword(e.target.value)}
                                placeholder={t(COPY.auth.confirmPassword)}
                                required
                                className="modern-input"
                            />
                        </div>
                        <button type="submit" className="login-button">
                            {t(COPY.auth.resetAction)}
                        </button>
                    </form>
                )}

                <div className="login-footer">
                    <span>{t(COPY.auth.remember)} <Link to="/login">{t(COPY.auth.signIn)}</Link></span>
                </div>
            </div>
        </div>
    );
};

export default ForgotPasswordPage;
