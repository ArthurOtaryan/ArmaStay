import React, { useState, useEffect, useRef } from 'react';
import { useNavigate } from 'react-router-dom';
import ApiService from '../../service/ApiService';
import UserAvatar, { emitProfileUpdated } from '../common/UserAvatar';
import { COPY } from '../../constants/uiCopy';
import { useUiLocale } from '../../context/UiLocaleContext';

const isAllowedProfilePhoto = (file) => {
    const type = (file.type || '').toLowerCase();
    const name = (file.name || '').toLowerCase();
    return /image\/(jpeg|jpg|pjpeg|png|webp)/.test(type)
        || /\.(jpe?g|png|webp)$/.test(name);
};

const EditProfilePage = () => {
    const { t } = useUiLocale();
    const [user, setUser] = useState(null);
    const [error, setError] = useState(null);
    const [success, setSuccess] = useState(null);
    const [uploadingPhoto, setUploadingPhoto] = useState(false);
    const photoInputRef = useRef(null);
    const navigate = useNavigate();

    useEffect(() => {
        const fetchUserProfile = async () => {
            try {
                const response = await ApiService.getUserProfile();
                setUser(response.user);
            } catch (loadError) {
                setError(loadError.response?.data?.message || loadError.message);
            }
        };

        fetchUserProfile();
    }, []);

    const handleDeleteProfile = async () => {
        if (!window.confirm(t(COPY.profile.deleteAsk))) {
            return;
        }
        try {
            const response = await ApiService.deleteMyProfile();
            if (response.statusCode === 200) {
                setSuccess(t(COPY.profile.deleted));
                localStorage.clear();
                setTimeout(() => {
                    navigate('/register');
                }, 2000);
            }
        } catch (deleteError) {
            setError(deleteError.response?.data?.message || t(COPY.profile.deleteFail));
        }
    };

    const handlePhotoChange = async (event) => {
        const file = event.target.files?.[0];
        event.target.value = '';
        if (!file) {
            return;
        }
        if (!isAllowedProfilePhoto(file)) {
            setError(t(COPY.profile.photoType));
            return;
        }
        try {
            setUploadingPhoto(true);
            setError(null);
            const response = await ApiService.uploadProfilePhoto(file);
            if (response.statusCode === 200 && response.user) {
                setUser(response.user);
                emitProfileUpdated(response.user);
                setSuccess(t(COPY.profile.photoUpdated));
            } else {
                setError(response.message || t(COPY.profile.photoFail));
            }
        } catch (err) {
            setError(err.response?.data?.message || err.message);
        } finally {
            setUploadingPhoto(false);
        }
    };

    return (
        <div className="edit-profile-page">
            <h1>{t(COPY.profile.edit)}</h1>
            {error && <p className="error-message">{error}</p>}
            {success && <p className="success-message">{success}</p>}
            {user && (
                <div className="profile-details">
                    <div className="profile-identity">
                        <UserAvatar
                            user={user}
                            size={72}
                            uploading={uploadingPhoto}
                            onClick={() => photoInputRef.current?.click()}
                        />
                        <input
                            ref={photoInputRef}
                            type="file"
                            accept="image/jpeg,image/png,image/webp"
                            hidden
                            onChange={handlePhotoChange}
                        />
                        <p className="profile-photo-hint">
                            {uploadingPhoto ? t(COPY.profile.uploading) : t(COPY.profile.photoHint)}
                        </p>
                    </div>
                    <div className="detail-list">
                        <div className="detail-row">
                            <span>{t(COPY.common.name)}</span>
                            <span>{user.firstName} {user.lastName}</span>
                        </div>
                        <div className="detail-row">
                            <span>{t(COPY.common.email)}</span>
                            <span>{user.email}</span>
                        </div>
                        <div className="detail-row">
                            <span>{t(COPY.common.phone)}</span>
                            <span>{user.fullPhoneNumber}</span>
                        </div>
                    </div>
                    <div className="profile-actions">
                        <button type="button" className="delete-profile-button" onClick={handleDeleteProfile}>
                            {t(COPY.profile.deleteProfile)}
                        </button>
                    </div>
                </div>
            )}
        </div>
    );
};

export default EditProfilePage;
