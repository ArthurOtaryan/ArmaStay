import React, { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import ApiService from '../../service/ApiService';
import { COPY } from '../../constants/uiCopy';
import { useUiLocale } from '../../context/UiLocaleContext';
import { useMoney } from '../../context/FxRatesContext';
import { apartmentRoomsLabel } from '../../constants/apartmentRooms';
import { isHouseListing, listingProductLabel } from '../../constants/propertyKind';
import { normalizeRejectNote, rejectNoteReady, REJECT_NOTE_MAX } from '../../service/moderationNote';
import '../../styles/landlord.css';

const FILTERS = [
    { id: 'PENDING', label: 'Pending' },
    { id: 'APPROVED', label: 'Approved' },
    { id: 'REJECTED', label: 'Rejected' },
    { id: '', label: 'All' }
];

const AdminModerationPage = () => {
    const { t, locale } = useUiLocale();
    const { formatMoneyPerNight } = useMoney();
    const navigate = useNavigate();
    const [status, setStatus] = useState('PENDING');
    const [rooms, setRooms] = useState([]);
    const [error, setError] = useState('');
    const [loading, setLoading] = useState(true);
    const [rejectingId, setRejectingId] = useState(null);
    const [rejectNote, setRejectNote] = useState('');

    const loadRooms = async (nextStatus = status) => {
        try {
            setLoading(true);
            const response = await ApiService.getAdminRooms(nextStatus || undefined);
            setRooms(response.roomList || []);
            setError('');
        } catch (err) {
            setError(err.response?.data?.message || err.message);
        } finally {
            setLoading(false);
        }
    };

    useEffect(() => {
        loadRooms(status);
        setRejectingId(null);
        setRejectNote('');
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [status]);

    const moderate = async (roomId, action) => {
        try {
            if (action === 'reject' && !rejectNoteReady(rejectNote)) {
                setError(t(COPY.admin.rejectRequired));
                return;
            }
            const response = action === 'approve'
                ? await ApiService.approveAdminRoom(roomId)
                : await ApiService.rejectAdminRoom(roomId, normalizeRejectNote(rejectNote));
            if (response.statusCode === 200) {
                setRejectingId(null);
                setRejectNote('');
                await loadRooms(status);
            } else {
                setError(response.message);
            }
        } catch (err) {
            setError(err.response?.data?.message || err.message);
        }
    };

    return (
        <div className="moderation-page">
            <h1>{t(COPY.admin.moderation)}</h1>
            <p className="landlord-subtitle">{t(COPY.admin.moderationLead)}</p>
            <div className="moderation-toolbar">
                <div className="moderation-filters">
                    {FILTERS.map((filter) => (
                        <button
                            key={filter.label}
                            className={status === filter.id ? 'active' : ''}
                            onClick={() => setStatus(filter.id)}
                        >
                            {filter.id === 'PENDING' ? t(COPY.admin.pending)
                                : filter.id === 'APPROVED' ? t(COPY.admin.approved)
                                : filter.id === 'REJECTED' ? t(COPY.admin.rejected)
                                : t(COPY.admin.all)}
                        </button>
                    ))}
                </div>
                <button className="ghost-btn" onClick={() => navigate('/admin')}>{t(COPY.admin.backAdmin)}</button>
            </div>
            {error && <p className="error-message">{error}</p>}
            {loading && <p className="landlord-subtitle">{t(COPY.common.loading)}</p>}
            {!loading && rooms.length === 0 && (
                <div className="empty-state">{t(COPY.admin.emptyFilter)}</div>
            )}
            <div className="moderation-grid">
                {rooms.map((room) => (
                    <article key={room.id} className="moderation-card">
                        <img
                            src={room.roomPhotoUrl || room.images?.[0]?.url}
                            alt={room.hotelName}
                            onError={(e) => {
                                e.target.onerror = null;
                                e.target.src = 'https://via.placeholder.com/400x300?text=Listing';
                            }}
                        />
                        <div className="moderation-card-body">
                            <span className={`status-badge status-${room.moderationStatus}`}>{t(COPY.status[room.moderationStatus]) || room.moderationStatus}</span>
                            <h3>{room.hotelName || listingProductLabel(room, locale)}</h3>
                            <p className="listing-meta">
                                {[
                                    room.city,
                                    listingProductLabel(room, locale),
                                    isHouseListing(room)
                                        ? apartmentRoomsLabel(room.apartmentRooms, locale)
                                        : room.roomType,
                                    formatMoneyPerNight(room.roomPrice)
                                ].filter(Boolean).join(' · ')}
                            </p>
                            <p className="listing-meta">
                                {t(COPY.admin.hostLine, `${room.ownerFirstName} ${room.ownerLastName}`, room.ownerEmail)}
                            </p>
                            {room.moderationStatus === 'REJECTED' && room.moderationNote && (
                                <p className="moderation-note">{t(COPY.admin.reason)}: {room.moderationNote}</p>
                            )}
                            {rejectingId === room.id && (
                                <label className="moderation-reject-box">
                                    {t(COPY.admin.reasonHost)}
                                    <textarea
                                        value={rejectNote}
                                        maxLength={REJECT_NOTE_MAX}
                                        onChange={(event) => setRejectNote(event.target.value)}
                                        placeholder={t(COPY.admin.reasonPh)}
                                    />
                                </label>
                            )}
                            <div className="moderation-card-actions">
                                <button className="ghost-btn" onClick={() => navigate(`/admin/moderation/${room.id}`)}>
                                    {t(COPY.admin.open)}
                                </button>
                                {room.moderationStatus !== 'APPROVED' && (
                                    <button className="approve-btn" onClick={() => moderate(room.id, 'approve')}>{t(COPY.admin.approve)}</button>
                                )}
                                {room.moderationStatus !== 'REJECTED' && rejectingId === room.id && (
                                    <button
                                        className="reject-btn"
                                        disabled={!rejectNoteReady(rejectNote)}
                                        onClick={() => moderate(room.id, 'reject')}
                                    >
                                        {t(COPY.admin.confirmReject)}
                                    </button>
                                )}
                                {room.moderationStatus !== 'REJECTED' && rejectingId !== room.id && (
                                    <button
                                        className="reject-btn"
                                        onClick={() => {
                                            setError('');
                                            setRejectingId(room.id);
                                            setRejectNote('');
                                        }}
                                    >
                                        {t(COPY.admin.reject)}
                                    </button>
                                )}
                            </div>
                        </div>
                    </article>
                ))}
            </div>
        </div>
    );
};

export default AdminModerationPage;
