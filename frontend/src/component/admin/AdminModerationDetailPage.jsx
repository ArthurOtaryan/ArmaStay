import React, { useEffect, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import ApiService from '../../service/ApiService';
import { apartmentRoomsLabel } from '../../constants/apartmentRooms';
import { isHouseListing, listingProductLabel } from '../../constants/propertyKind';
import { useMoney } from '../../context/FxRatesContext';
import { normalizeRejectNote, rejectNoteReady, REJECT_NOTE_MAX } from '../../service/moderationNote';
import '../../styles/landlord.css';
import AmenityChanges from './AmenityChanges';

const AdminModerationDetailPage = () => {
    const { roomId } = useParams();
    const navigate = useNavigate();
    const { formatMoneyPerNight } = useMoney();
    const [room, setRoom] = useState(null);
    const [error, setError] = useState('');
    const [rejectNote, setRejectNote] = useState('');

    const loadRoom = async () => {
        try {
            const response = await ApiService.getAdminRoom(roomId);
            setRoom(response.room);
            setRejectNote('');
            setError('');
        } catch (err) {
            setError(err.response?.data?.message || err.message);
        }
    };

    useEffect(() => {
        loadRoom();
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [roomId]);

    const run = async (fn) => {
        try {
            const response = await fn();
            if (response.statusCode === 200) {
                if (fn === deleteFn) {
                    navigate('/admin/moderation');
                    return;
                }
                setRoom(response.room || room);
                setRejectNote('');
            } else {
                setError(response.message);
            }
        } catch (err) {
            setError(err.response?.data?.message || err.message);
        }
    };

    const deleteFn = () => ApiService.deleteAdminModeratedRoom(roomId);

    const rejectListing = () => {
        if (!rejectNoteReady(rejectNote)) {
            setError('Rejection reason is required');
            return Promise.resolve({ statusCode: 400, message: 'Rejection reason is required' });
        }
        return ApiService.rejectAdminRoom(roomId, normalizeRejectNote(rejectNote));
    };

    if (!room && !error) {
        return <p className="landlord-subtitle">Loading...</p>;
    }

    return (
        <div className="moderation-detail">
            <button className="ghost-btn" onClick={() => navigate('/admin/moderation')}>Back</button>
            {error && <p className="error-message">{error}</p>}
            {room && (
                <>
                    <h2>{room.hotelName || listingProductLabel(room)}</h2>
                    <span className={`status-badge status-${room.moderationStatus}`}>{room.moderationStatus}</span>
                    <p className="listing-meta">{room.city} · {room.address}</p>
                    <p className="listing-meta">
                        {[
                            listingProductLabel(room),
                            isHouseListing(room)
                                ? apartmentRoomsLabel(room.apartmentRooms)
                                : room.roomType,
                            formatMoneyPerNight(room.roomPrice)
                        ].filter(Boolean).join(' · ')}
                    </p>
                    <p className="listing-meta">
                        Host: {room.ownerFirstName} {room.ownerLastName} — {room.ownerEmail || 'platform catalog'}
                    </p>
                    {room.moderationStatus === 'REJECTED' && room.moderationNote && (
                        <p className="moderation-note">Reason: {room.moderationNote}</p>
                    )}
                    <p>{room.roomDescription}</p>
                    <AmenityChanges changes={room.amenityChanges} amenities={room.amenities} />
                    <div className="moderation-gallery">
                        {(room.images || []).map((image) => (
                            <img key={image.id} src={image.url} alt="" />
                        ))}
                        {(!room.images || room.images.length === 0) && room.roomPhotoUrl && (
                            <img src={room.roomPhotoUrl} alt="" />
                        )}
                    </div>
                    {room.moderationStatus !== 'REJECTED' && (
                        <label className="moderation-reject-box">
                            Reason for the host
                            <textarea
                                value={rejectNote}
                                maxLength={REJECT_NOTE_MAX}
                                onChange={(event) => setRejectNote(event.target.value)}
                                placeholder="Required before Reject. The host will see this."
                            />
                        </label>
                    )}
                    <div className="moderation-detail-actions">
                        <button
                            type="button"
                            className="ghost-btn"
                            onClick={() => navigate(`/admin/rooms/${roomId}/calendar`)}
                        >
                            Occupancy
                        </button>
                        <button className="approve-btn" onClick={() => run(() => ApiService.approveAdminRoom(roomId))}>
                            Approve
                        </button>
                        {room.moderationStatus !== 'REJECTED' && (
                            <button
                                className="reject-btn"
                                disabled={!rejectNoteReady(rejectNote)}
                                onClick={() => run(rejectListing)}
                            >
                                Reject
                            </button>
                        )}
                        <button
                            className="danger-btn"
                            onClick={() => {
                                if (window.confirm('Delete this listing? Listings with bookings cannot be deleted.')) {
                                    run(deleteFn);
                                }
                            }}
                        >
                            Delete
                        </button>
                    </div>
                </>
            )}
        </div>
    );
};

export default AdminModerationDetailPage;
