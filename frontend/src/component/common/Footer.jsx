import React from 'react';
import { Link } from 'react-router-dom';
import { BRAND_NAME, BRAND_CONTACT_EMAIL, BRAND_PHONE } from '../../branding';
import { COPY } from '../../constants/uiCopy';
import { useUiLocale } from '../../context/UiLocaleContext';
import { useMoney } from '../../context/FxRatesContext';
import '../../styles/common.css';

const FooterComponent = () => {
    const { t } = useUiLocale();
    const { priceCaption } = useMoney();
    return (
        <footer className="footer">
            <div className="footer-content">
                <div className="footer-section">
                    <h3>{BRAND_NAME}</h3>
                    <p>{t(COPY.common.brandTagline)}</p>
                </div>
                
                <div className="footer-section">
                    <h4>{t(COPY.footer.links)}</h4>
                    <ul>
                        <li><Link to="/home">{t(COPY.nav.home)}</Link></li>
                        <li><Link to="/rooms">{t(COPY.footer.rooms)}</Link></li>
                        <li><Link to="/map">{t(COPY.nav.map)}</Link></li>
                        <li><Link to="/find-booking">{t(COPY.nav.booking)}</Link></li>
                        <li><Link to="/login">{t(COPY.nav.login)}</Link></li>
                        <li><Link to="/register">{t(COPY.nav.register)}</Link></li>
                    </ul>
                </div>

                <div className="footer-section">
                    <h4>{t(COPY.footer.contact)}</h4>
                    <ul className="contact-info">
                        <li>{t(COPY.common.email)}: {BRAND_CONTACT_EMAIL}</li>
                        <li>{t(COPY.common.phone)}: {BRAND_PHONE}</li>
                        <li>{t(COPY.common.address)}: {t(COPY.common.brandAddress)}</li>
                    </ul>
                </div>
            </div>
            
            <div className="footer-bottom">
                <p>&copy; {new Date().getFullYear()} {BRAND_NAME}. {t(COPY.common.pricesAre, priceCaption)}</p>
            </div>
        </footer>
    );
};

export default FooterComponent;
