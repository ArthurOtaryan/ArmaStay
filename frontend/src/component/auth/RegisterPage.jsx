import React, { useState, useRef } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import CountryCodeSelect, { phoneMaxLength } from '../common/CountryCodeSelect';
import ReCAPTCHA from 'react-google-recaptcha';
import ApiService from '../../service/ApiService';
import { BRAND_NAME } from '../../branding';
import { COPY } from '../../constants/uiCopy';
import { useUiLocale } from '../../context/UiLocaleContext';
import '../../styles/LoginPage.css';
import '../../styles/RegisterPage.css';

const RegisterPage = () => {
    const { t } = useUiLocale();
    const navigate = useNavigate();
    const recaptchaRef = useRef(null);
    const [formData, setFormData] = useState({
        firstName: '',
        lastName: '',
        email: '',
        password: '',
        confirmPassword: '',
        countryCode: '',
        phoneNumber: '',
        role: 'USER',
    });

    const [error, setError] = useState('');
    const [fieldErrors, setFieldErrors] = useState({});
    const [success, setSuccess] = useState('');
    const [captchaValue, setCaptchaValue] = useState(null);

    const showServerError = (message) => {
        let text = message || t(COPY.auth.registerFailed);
        if (message && message.includes('entered more')) {
            text = t(COPY.auth.phoneArmeniaLong);
        } else if (message && message.includes('entered fewer')) {
            text = t(COPY.auth.phoneArmeniaShort);
        } else if (message && message.includes('at least 8')) {
            text = t(COPY.auth.passwordShort);
        } else if (message && message.includes('only digits')) {
            text = t(COPY.auth.phoneDigits);
        }
        const onPhone = message && (message.includes('phone') || message.includes('digit') || message.includes('Armenian'));
        setError(text);
        setFieldErrors(onPhone ? { phoneNumber: text } : { form: text });
    };

    const phoneProblem = (countryCode, phoneNumber) => {
        const digits = phoneNumber.trim();
        if (!digits) {
            return t(COPY.auth.phoneRequired);
        }
        if (!/^\d+$/.test(digits)) {
            return t(COPY.auth.phoneDigits);
        }
        const max = phoneMaxLength(countryCode);
        if (countryCode === '+374' && digits.length > 8) {
            return t(COPY.auth.phoneArmeniaLong);
        }
        if (countryCode === '+374' && digits.length < 8) {
            return t(COPY.auth.phoneArmeniaShort);
        }
        if (max && digits.length > max) {
            return t(COPY.auth.phoneTooLong).replace('{n}', String(max));
        }
        return '';
    };

    const validateForm = () => {
        const next = {};
        if (!formData.firstName.trim()) {
            next.firstName = t(COPY.auth.firstRequired);
        }
        if (!formData.lastName.trim()) {
            next.lastName = t(COPY.auth.lastRequired);
        }
        if (!formData.email.trim()) {
            next.email = t(COPY.auth.emailRequired);
        } else if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(formData.email)) {
            next.email = t(COPY.auth.emailInvalid);
        }
        if (!formData.password) {
            next.password = t(COPY.auth.passwordRequired);
        } else if (formData.password.length < 8) {
            next.password = t(COPY.auth.passwordShort);
        }
        if (formData.password && formData.password !== formData.confirmPassword) {
            next.confirmPassword = t(COPY.auth.passwordMismatch);
        }
        if (!formData.countryCode) {
            next.countryCode = t(COPY.auth.countryRequired);
        }
        const phoneMessage = formData.countryCode ? phoneProblem(formData.countryCode, formData.phoneNumber) : '';
        if (phoneMessage) {
            next.phoneNumber = phoneMessage;
        }
        if (!captchaValue) {
            next.captcha = t(COPY.auth.captcha);
        }
        setFieldErrors(next);
        const first = Object.values(next).find(Boolean) || '';
        setError(first);
        return !first;
    };

    const handleChange = (e) => {
        const { name, value } = e.target;
        setFormData(prevState => ({
            ...prevState,
            [name]: value
        }));
        setFieldErrors((prev) => {
            const next = { ...prev, [name]: '' };
            setError(Object.values(next).find(Boolean) || '');
            return next;
        });
    };

    const handleCaptchaChange = (value) => {
        setCaptchaValue(value);
        setError('');
    };

    const handleSubmit = async (e) => {
        e.preventDefault();
        setError('');
        setSuccess('');

        if (!validateForm()) {
            return;
        }

        try {
            const requestData = {
                firstName: formData.firstName.trim(),
                lastName: formData.lastName.trim(),
                email: formData.email.trim(),
                password: formData.password,
                countryCode: formData.countryCode,
                phoneNumber: formData.phoneNumber.trim(),
                role: formData.role,
                captchaToken: captchaValue
            };

            const data = await ApiService.registerUser(requestData);

            if (data.statusCode === 200 || data.statusCode === 201) {
                const alreadyRegistered = typeof data.message === 'string'
                    && data.message.includes('already registered');
                setSuccess(
                    alreadyRegistered
                        ? t(COPY.auth.signInIfExists)
                        : formData.role === 'LANDLORD'
                            ? t(COPY.auth.hostCreated)
                            : t(COPY.auth.guestCreated)
                );
                setTimeout(() => {
                    navigate('/login');
                }, 2000);
            } else {
                showServerError(data.message);
                recaptchaRef.current?.reset();
            }
        } catch (err) {
            console.error('Registration error:', err);
            showServerError(err.response?.data?.message || t(COPY.auth.network));
            recaptchaRef.current?.reset();
        }
    };

    return (
        <div className="login-container">
            <div className="login-card login-card--wide">
                <div className="login-header">
                    <h2>{t(COPY.auth.create)}</h2>
                    <p>
                        {formData.role === 'LANDLORD'
                            ? t(COPY.auth.joinHost)
                            : t(COPY.auth.joinGuest, BRAND_NAME)}
                    </p>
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

                <form onSubmit={handleSubmit} className="login-form">
                    <div className="role-choice">
                        <button
                            type="button"
                            className={`role-choice-card ${formData.role === 'USER' ? 'selected' : ''}`}
                            onClick={() => setFormData((prev) => ({ ...prev, role: 'USER' }))}
                        >
                            <strong>{t(COPY.common.guest)}</strong>
                            <span>{t(COPY.auth.guestSearch)}</span>
                        </button>
                        <button
                            type="button"
                            className={`role-choice-card ${formData.role === 'LANDLORD' ? 'selected' : ''}`}
                            onClick={() => setFormData((prev) => ({ ...prev, role: 'LANDLORD' }))}
                        >
                            <strong>{t(COPY.common.host)}</strong>
                            <span>{t(COPY.auth.hostList)}</span>
                        </button>
                    </div>
                    <div className="form-row">
                        <div className="form-group">
                            <input
                                id="firstName"
                                type="text"
                                name="firstName"
                                value={formData.firstName}
                                onChange={handleChange}
                                required
                                placeholder={t(COPY.auth.firstName)}
                                className={`modern-input${fieldErrors.firstName ? ' invalid' : ''}`}
                            />
                            {fieldErrors.firstName && <p className="field-error">{fieldErrors.firstName}</p>}
                        </div>
                        <div className="form-group">
                            <input
                                id="lastName"
                                type="text"
                                name="lastName"
                                value={formData.lastName}
                                onChange={handleChange}
                                required
                                placeholder={t(COPY.auth.lastName)}
                                className={`modern-input${fieldErrors.lastName ? ' invalid' : ''}`}
                            />
                            {fieldErrors.lastName && <p className="field-error">{fieldErrors.lastName}</p>}
                        </div>
                    </div>

                    <div className="form-group">
                        <input
                            id="email"
                            type="email"
                            name="email"
                            value={formData.email}
                            onChange={handleChange}
                            required
                            placeholder={t(COPY.auth.email)}
                            className={`modern-input${fieldErrors.email ? ' invalid' : ''}`}
                        />
                        {fieldErrors.email && <p className="field-error">{fieldErrors.email}</p>}
                    </div>

                    <div className="form-group">
                        <input
                            id="password"
                            type="password"
                            name="password"
                            value={formData.password}
                            onChange={handleChange}
                            required
                            placeholder={t(COPY.auth.password)}
                            className={`modern-input${fieldErrors.password ? ' invalid' : ''}`}
                        />
                        {fieldErrors.password && <p className="field-error">{fieldErrors.password}</p>}
                    </div>

                    <div className="form-group">
                        <input
                            id="confirmPassword"
                            type="password"
                            name="confirmPassword"
                            value={formData.confirmPassword}
                            onChange={handleChange}
                            required
                            placeholder={t(COPY.auth.repeatPassword)}
                            className={`modern-input${fieldErrors.confirmPassword ? ' invalid' : ''}`}
                        />
                        {fieldErrors.confirmPassword && <p className="field-error">{fieldErrors.confirmPassword}</p>}
                    </div>

                    <div className="form-row">
                        <div className="form-group">
                            <CountryCodeSelect
                                id="countryCode"
                                value={formData.countryCode}
                                onChange={(e) => handleChange({ target: { name: 'countryCode', value: e.target.value } })}
                                className={`modern-input${fieldErrors.countryCode ? ' invalid' : ''}`}
                            />
                            {fieldErrors.countryCode && <p className="field-error">{fieldErrors.countryCode}</p>}
                        </div>

                        <div className="form-group">
                            <input
                                id="phoneNumber"
                                type="tel"
                                name="phoneNumber"
                                value={formData.phoneNumber}
                                onChange={handleChange}
                                required
                                placeholder={t(COPY.auth.phoneNumber)}
                                className={`modern-input${fieldErrors.phoneNumber ? ' invalid' : ''}`}
                            />
                            {fieldErrors.phoneNumber && <p className="field-error">{fieldErrors.phoneNumber}</p>}
                        </div>
                    </div>

                    <div className="form-group recaptcha-wrap">
                        {process.env.REACT_APP_RECAPTCHA_SITE_KEY ? (
                            <ReCAPTCHA
                                ref={recaptchaRef}
                                sitekey={process.env.REACT_APP_RECAPTCHA_SITE_KEY}
                                onChange={handleCaptchaChange}
                                theme="light"
                            />
                        ) : (
                            <p className="field-error">{t(COPY.auth.captcha)}</p>
                        )}
                        {fieldErrors.captcha && <p className="field-error">{fieldErrors.captcha}</p>}
                    </div>

                    <button type="submit" className="login-button">
                        {formData.role === 'LANDLORD' ? t(COPY.auth.createHost) : t(COPY.auth.createGuest)}
                    </button>
                </form>

                <div className="login-footer">
                    <span>{t(COPY.auth.haveAccount)}</span>
                    <Link to="/login">{t(COPY.auth.signHere)}</Link>
                </div>
            </div>
        </div>
    );
};

export default RegisterPage;
