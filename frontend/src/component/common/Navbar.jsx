import React, { useState, useEffect } from 'react';
import { NavLink, useLocation, useNavigate } from 'react-router-dom';
import ApiService from '../../service/ApiService';
import { releasePendingCheckout } from '../../service/checkoutHold';
import { BRAND_NAME } from '../../branding';
import { COPY } from '../../constants/uiCopy';
import { UI_LOCALES } from '../../constants/uiLocale';
import { useUiLocale } from '../../context/UiLocaleContext';
import UserAvatar from './UserAvatar';
import '../../styles/common.css';

function navClass(extra = '') {
    return ({ isActive }) => [extra, isActive ? 'active' : ''].filter(Boolean).join(' ');
}

function LangFlag({ code }) {
    if (code === 'en') {
        return (
            <svg className="nav-lang-flag" viewBox="0 0 60 30" aria-hidden="true">
                <clipPath id="hb-flag-en">
                    <rect width="60" height="30" />
                </clipPath>
                <g clipPath="url(#hb-flag-en)">
                    <rect width="60" height="30" fill="#012169" />
                    <path d="M0 0 L60 30 M60 0 L0 30" stroke="#fff" strokeWidth="6" />
                    <path d="M0 0 L60 30 M60 0 L0 30" stroke="#C8102E" strokeWidth="4" />
                    <path d="M30 0 V30 M0 15 H60" stroke="#fff" strokeWidth="10" />
                    <path d="M30 0 V30 M0 15 H60" stroke="#C8102E" strokeWidth="6" />
                </g>
            </svg>
        );
    }
    if (code === 'ru') {
        return (
            <svg className="nav-lang-flag" viewBox="0 0 9 6" aria-hidden="true">
                <rect width="9" height="2" fill="#fff" />
                <rect y="2" width="9" height="2" fill="#0039A6" />
                <rect y="4" width="9" height="2" fill="#D52B1E" />
            </svg>
        );
    }
    return (
        <svg className="nav-lang-flag" viewBox="0 0 9 6" aria-hidden="true">
            <rect width="9" height="2" fill="#D90012" />
            <rect y="2" width="9" height="2" fill="#0033A0" />
            <rect y="4" width="9" height="2" fill="#F2A800" />
        </svg>
    );
}

function BrandMark() {
    return (
        <svg className="navbar-mark" viewBox="0 0 32 32" aria-hidden="true">
            <rect width="32" height="32" rx="9" fill="currentColor" />
            <path fill="#ffffff" d="M4.8 24.2 13.1 8.6 16.7 15.6 20.5 9.8 27.2 24.2Z" />
            <path fill="#fbe3d6" d="M11.6 11.4 13.1 8.6 14.6 11.4Z" />
        </svg>
    );
}

function Navbar() {
    const { locale, setLocale, t } = useUiLocale();
    const isAuthenticated = ApiService.isAuthenticated();
    const isAdmin = ApiService.isAdmin();
    const isUser = ApiService.isUser();
    const isLandlord = ApiService.isLandlord();
    const navigate = useNavigate();
    const { pathname } = useLocation();
    const [isMenuOpen, setIsMenuOpen] = useState(false);
    const [currentUser, setCurrentUser] = useState(null);
    const [unreadCount, setUnreadCount] = useState(0);
    const [isScrolled, setIsScrolled] = useState(false);

    useEffect(() => {
        const onScroll = () => setIsScrolled(window.scrollY > 4);
        onScroll();
        window.addEventListener('scroll', onScroll, { passive: true });
        return () => window.removeEventListener('scroll', onScroll);
    }, []);

    useEffect(() => {
        const handleClickOutside = (event) => {
            if (isMenuOpen && !event.target.closest('.navbar-ul') && !event.target.closest('.hamburger-menu')) {
                setIsMenuOpen(false);
            }
        };

        document.addEventListener('click', handleClickOutside);
        return () => document.removeEventListener('click', handleClickOutside);
    }, [isMenuOpen]);

    useEffect(() => {
        const handleResize = () => {
            if (window.innerWidth > 1024) {
                setIsMenuOpen(false);
            }
        };

        window.addEventListener('resize', handleResize);
        return () => window.removeEventListener('resize', handleResize);
    }, []);

    useEffect(() => {
        document.body.classList.toggle('nav-open', isMenuOpen);
        return () => document.body.classList.remove('nav-open');
    }, [isMenuOpen]);

    useEffect(() => {
        if (!isAuthenticated || (!isUser && !isLandlord)) {
            setCurrentUser(null);
            return undefined;
        }

        let cancelled = false;
        ApiService.getUserProfile()
            .then((response) => {
                if (!cancelled && response?.user) {
                    setCurrentUser(response.user);
                }
            })
            .catch(() => {
                if (!cancelled) {
                    setCurrentUser(null);
                }
            });

        const onProfileUpdated = (event) => {
            if (event.detail) {
                setCurrentUser((prev) => ({ ...prev, ...event.detail }));
            }
        };
        window.addEventListener('hb-profile-updated', onProfileUpdated);

        return () => {
            cancelled = true;
            window.removeEventListener('hb-profile-updated', onProfileUpdated);
        };
    }, [isAuthenticated, isUser, isLandlord]);

    useEffect(() => {
        if (!isAuthenticated || (!isUser && !isLandlord)) {
            setUnreadCount(0);
            return undefined;
        }

        let cancelled = false;
        const pullUnread = () => {
            ApiService.getHostThreads()
                .then((response) => {
                    if (!cancelled) {
                        setUnreadCount(Number(response?.unreadCount) || 0);
                    }
                })
                .catch(() => {
                    if (!cancelled) {
                        setUnreadCount(0);
                    }
                });
        };

        pullUnread();
        const timer = setInterval(pullUnread, 15000);
        return () => {
            cancelled = true;
            clearInterval(timer);
        };
    }, [isAuthenticated, isUser, isLandlord, pathname]);

    const handleLogout = async () => {
        await releasePendingCheckout();
        ApiService.logout();
        setCurrentUser(null);
        setIsMenuOpen(false);
        navigate('/home');
    };

    const toggleMenu = (e) => {
        e.stopPropagation();
        setIsMenuOpen(!isMenuOpen);
    };

    const closeMenu = () => {
        setIsMenuOpen(false);
    };

    const tabClass = (active) => navClass(active ? 'active' : '');

    return (
        <>
        <nav className={`navbar${isScrolled ? ' is-scrolled' : ''}`}>
            {isMenuOpen && (
                <div
                    className="navbar-overlay"
                    onClick={closeMenu}
                    aria-hidden="true"
                />
            )}
            <div className="navbar-inner">
                <div className={`navbar-brand${isAuthenticated ? ' is-compact' : ''}`}>
                    <NavLink to="/home" onClick={closeMenu} aria-label={BRAND_NAME}>
                        <BrandMark />
                        <span className="navbar-wordmark">{BRAND_NAME}</span>
                    </NavLink>
                </div>

                <ul className={`navbar-ul ${isMenuOpen ? 'open' : ''}`}>
                    <li className="nav-phone-main"><NavLink to="/home" className={navClass()} onClick={closeMenu}>{t(COPY.nav.home)}</NavLink></li>
                    <li className="nav-phone-main"><NavLink to="/rooms" className={navClass()} onClick={closeMenu}>{t(COPY.nav.search)}</NavLink></li>
                    <li className="nav-phone-main"><NavLink to="/map" className={navClass()} onClick={closeMenu}>{t(COPY.nav.map)}</NavLink></li>
                    <li className="nav-phone-main"><NavLink to="/route" className={navClass()} onClick={closeMenu}>{t(COPY.nav.route)}</NavLink></li>
                    {(isUser || isLandlord) && (
                        <li className="nav-phone-main">
                            <NavLink to="/messages" className={navClass()} onClick={closeMenu}>
                                {t(COPY.nav.messages)}
                                {unreadCount > 0 && (
                                    <span className="nav-unread" aria-label={t(COPY.messages.unread, unreadCount)}>
                                        {unreadCount > 99 ? '99+' : unreadCount}
                                    </span>
                                )}
                            </NavLink>
                        </li>
                    )}
                    {!isLandlord && <li className="nav-phone-main"><NavLink to="/find-booking" className={navClass()} onClick={closeMenu}>{t(COPY.nav.booking)}</NavLink></li>}

                    {isAuthenticated && !isLandlord && <li className="nav-phone-extra"><NavLink to="/chat" className={navClass('nav-ai')} onClick={closeMenu}><i className="fas fa-wand-magic-sparkles" aria-hidden="true"></i>{t(COPY.nav.chat)}</NavLink></li>}
                    {isLandlord && <li className="nav-phone-main"><NavLink to="/landlord" className={navClass()} onClick={closeMenu}>{t(COPY.nav.listings)}</NavLink></li>}
                    {isAdmin && <li className="nav-phone-extra"><NavLink to="/admin" className={navClass()} onClick={closeMenu}>{t(COPY.nav.admin)}</NavLink></li>}

                    {!isAuthenticated && <li className="nav-phone-main"><NavLink to="/login" className={navClass()} onClick={closeMenu}>{t(COPY.nav.login)}</NavLink></li>}
                    {!isAuthenticated && (
                        <li className="nav-phone-extra">
                            <NavLink to="/register" className={navClass('nav-cta')} onClick={closeMenu}>
                                {t(COPY.nav.register)}
                            </NavLink>
                        </li>
                    )}
                </ul>

                <div className="navbar-end">
                    <div className="nav-lang" role="group" aria-label={t(COPY.common.language)}>
                        {UI_LOCALES.map((code) => (
                            <button
                                key={code}
                                type="button"
                                className={`nav-lang-btn${locale === code ? ' is-active' : ''}`}
                                aria-pressed={locale === code}
                                onClick={() => setLocale(code)}
                            >
                                <span className="nav-lang-code">{code.toUpperCase()}</span>
                                <LangFlag code={code} />
                            </button>
                        ))}
                    </div>
                    {isAuthenticated && (
                        <div className="nav-session">
                            {(isUser || isLandlord) && (
                                <NavLink
                                    to="/profile"
                                    className={navClass('nav-avatar-link')}
                                    onClick={closeMenu}
                                    aria-label={t(COPY.common.profile)}
                                    title={t(COPY.common.profile)}
                                >
                                    <UserAvatar user={currentUser} size={36} />
                                </NavLink>
                            )}
                            <button
                                type="button"
                                onClick={handleLogout}
                                className="nav-logout-btn"
                                aria-label={t(COPY.nav.logout)}
                                title={t(COPY.nav.logout)}
                            >
                                <i className="fas fa-door-open" aria-hidden="true"></i>
                            </button>
                        </div>
                    )}

                    <button
                        type="button"
                        className={`hamburger-menu${isMenuOpen ? ' open' : ''}`}
                        onClick={toggleMenu}
                        aria-label={isMenuOpen ? t(COPY.common.closeMenu) : t(COPY.common.openMenu)}
                        aria-expanded={isMenuOpen}
                    >
                        <span className={`hamburger-line ${isMenuOpen ? 'open' : ''}`}></span>
                        <span className={`hamburger-line ${isMenuOpen ? 'open' : ''}`}></span>
                        <span className={`hamburger-line ${isMenuOpen ? 'open' : ''}`}></span>
                    </button>
                </div>
            </div>
        </nav>
        <nav className="phone-tabbar" aria-label={t(COPY.nav.phoneNav)}>
            <NavLink to="/home" className={navClass()}>
                <i className="fas fa-house" aria-hidden="true"></i>
                <span>{t(COPY.nav.home)}</span>
            </NavLink>
            <NavLink
                to="/rooms"
                className={tabClass(pathname.startsWith('/rooms') || pathname.startsWith('/room-details'))}
            >
                <i className="fas fa-magnifying-glass" aria-hidden="true"></i>
                <span>{t(COPY.nav.search)}</span>
            </NavLink>
            <NavLink to="/map" className={navClass()}>
                <i className="fas fa-map" aria-hidden="true"></i>
                <span>{t(COPY.nav.map)}</span>
            </NavLink>
            {isLandlord ? (
                <NavLink to="/landlord" className={navClass()}>
                    <i className="fas fa-building" aria-hidden="true"></i>
                    <span>{t(COPY.nav.listingsShort)}</span>
                </NavLink>
            ) : (
                <NavLink to="/find-booking" className={navClass()}>
                    <i className="fas fa-suitcase" aria-hidden="true"></i>
                    <span>{t(COPY.nav.bookingShort)}</span>
                </NavLink>
            )}
            {isAuthenticated ? (
                <NavLink to="/profile" className={tabClass(pathname.startsWith('/profile') || pathname.startsWith('/edit-profile'))}>
                    <i className="fas fa-user" aria-hidden="true"></i>
                    <span>{t(COPY.common.profile)}</span>
                </NavLink>
            ) : (
                <NavLink to="/login" className={navClass()}>
                    <i className="fas fa-user" aria-hidden="true"></i>
                    <span>{t(COPY.nav.login)}</span>
                </NavLink>
            )}
        </nav>
        </>
    );
}

export default Navbar;
