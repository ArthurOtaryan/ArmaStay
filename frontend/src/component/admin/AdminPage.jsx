import React, { useState, useEffect } from "react";
import { useNavigate } from "react-router-dom";
import ApiService from '../../service/ApiService';
import { formatPersonName } from '../../service/userName';
import { COPY } from '../../constants/uiCopy';
import { useUiLocale } from '../../context/UiLocaleContext';
import DemoResetPanel from './DemoResetPanel';
import "../../styles/common.css";
import "../../styles/admin.css";

const AdminPage = () => {
    const { t } = useUiLocale();
    const [adminName, setAdminName] = useState('');
    const [summary, setSummary] = useState(null);
    const navigate = useNavigate();

    useEffect(() => {
        const fetchAdminName = async () => {
            try {
                const response = await ApiService.getUserProfile();
                setAdminName(formatPersonName(response.user));
            } catch (error) {
                console.error('Error fetching admin details:', error.message);
            }
        };

        const fetchSummary = async () => {
            try {
                const response = await ApiService.getAdminSummary();
                if (response?.statusCode === 200 && response.data) {
                    setSummary(response.data);
                }
            } catch (error) {
                setSummary(null);
            }
        };

        fetchAdminName();
        fetchSummary();
    }, []);

    return (
        <div className="admin-page">
            <h1 className="welcome-message">{t(COPY.admin.welcome, adminName)}</h1>
            <div className="admin-actions">
                {[
                    { to: '/admin/manage-bookings', icon: 'fa-calendar-check', title: t(COPY.admin.bookings),
                      note: summary ? `${t(COPY.admin.awaitingCount, summary.awaitingPayment)} · ${t(COPY.admin.confirmedWeek, summary.confirmedThisWeek)}` : null },
                    { to: '/admin/moderation', icon: 'fa-clipboard-check', title: t(COPY.admin.moderate),
                      note: summary ? t(COPY.admin.pendingCount, summary.pendingListings) : null },
                    { to: '/admin/events', icon: 'fa-ticket', title: t(COPY.events.menu) },
                    { to: '/admin/manage-hotels', icon: 'fa-hotel', title: t(COPY.admin.hotels) },
                    { to: '/admin/manage-rooms', icon: 'fa-bed', title: t(COPY.admin.rooms) },
                    { to: '/admin/honesty', icon: 'fa-scale-balanced', title: t(COPY.honesty.adminMenu) },
                    { to: '/admin/review-trust', icon: 'fa-user-shield', title: t(COPY.trust.adminMenu) }
                ].map((tile) => (
                    <button key={tile.to} type="button" className="admin-button" onClick={() => navigate(tile.to)}>
                        <i className={`fas ${tile.icon} admin-button-icon`} aria-hidden="true"></i>
                        <span className="admin-button-title">{tile.title}</span>
                        {tile.note && <span className="admin-button-count">{tile.note}</span>}
                        <i className="fas fa-arrow-right admin-button-arrow" aria-hidden="true"></i>
                    </button>
                ))}
            </div>
            <DemoResetPanel />
        </div>
    );
}

export default AdminPage;
