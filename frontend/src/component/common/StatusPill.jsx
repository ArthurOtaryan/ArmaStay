import React from 'react';
import { bookingStatusLabel } from '../../service/bookingStatus';

/** Booking status as a small coloured pill: confirmed green, waiting for payment amber, cancelled red. */
const StatusPill = ({ status, locale }) => {
    const value = String(status || 'CONFIRMED').toLowerCase().replace(/_/g, '-');
    return <span className={`status-pill status-pill--${value}`}>{bookingStatusLabel(status, locale)}</span>;
};

export default StatusPill;
