import React from 'react';
import './UserAvatar.css';

export const emitProfileUpdated = (user) => {
    window.dispatchEvent(new CustomEvent('hb-profile-updated', { detail: user }));
};

export const userInitials = (user) => {
    const first = (user?.firstName || '').trim().charAt(0);
    const last = (user?.lastName || '').trim().charAt(0);
    const letters = `${first}${last}`.toUpperCase();
    return letters || '?';
};

const UserAvatar = ({ user, size = 40, onClick, uploading = false, className = '' }) => {
    const photo = user?.profilePhotoUrl;
    const Tag = onClick ? 'button' : 'span';

    return (
        <Tag
            type={onClick ? 'button' : undefined}
            className={`user-avatar${onClick ? ' user-avatar--button' : ''}${className ? ` ${className}` : ''}`}
            style={{ width: size, height: size, fontSize: Math.max(12, Math.round(size * 0.36)) }}
            onClick={onClick}
            aria-label={onClick ? 'Change profile photo' : undefined}
            disabled={onClick ? uploading : undefined}
        >
            {photo ? (
                <img src={photo} alt="" />
            ) : (
                <span className="user-avatar-initials">{userInitials(user)}</span>
            )}
        </Tag>
    );
};

export default UserAvatar;
