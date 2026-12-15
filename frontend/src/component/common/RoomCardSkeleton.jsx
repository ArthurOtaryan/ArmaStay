import React from 'react';
import './RoomCardSkeleton.css';

/** Grey cards in the shape of the real ones while the list loads, so the page does not jump when it arrives. */
const RoomCardSkeleton = ({ count = 6, label }) => (
    <div className="room-skeleton-grid" role="status" aria-label={label}>
        {Array.from({ length: count }, (_, index) => (
            <div key={index} className="room-skeleton-card" aria-hidden="true">
                <div className="room-skeleton-photo hb-shimmer" />
                <div className="room-skeleton-body">
                    <div className="room-skeleton-line hb-shimmer" style={{ width: '72%' }} />
                    <div className="room-skeleton-line hb-shimmer" style={{ width: '46%' }} />
                    <div className="room-skeleton-line room-skeleton-line--thin hb-shimmer" style={{ width: '90%' }} />
                    <div className="room-skeleton-button hb-shimmer" />
                </div>
            </div>
        ))}
    </div>
);

export default RoomCardSkeleton;
