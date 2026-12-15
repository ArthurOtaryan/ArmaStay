import React, { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import ApiService from '../../service/ApiService';
import { COPY } from '../../constants/uiCopy';
import { useUiLocale } from '../../context/UiLocaleContext';
import '../../styles/admin.css';

const emptyHotel = {
    name: '',
    city: '',
    address: ''
};

const ManageHotelsPage = () => {
    const { t } = useUiLocale();
    const navigate = useNavigate();
    const [hotels, setHotels] = useState([]);
    const [form, setForm] = useState(emptyHotel);
    const [error, setError] = useState('');
    const [success, setSuccess] = useState('');

    const loadHotels = async () => {
        try {
            const response = await ApiService.getAdminHotels();
            setHotels(response.hotelList || []);
        } catch (loadError) {
            setError(loadError.response?.data?.message || loadError.message);
        }
    };

    useEffect(() => {
        loadHotels();
    }, []);

    const handleChange = (event) => {
        const { name, value } = event.target;
        setForm((prev) => ({ ...prev, [name]: value }));
    };

    const handleSubmit = async (event) => {
        event.preventDefault();
        setError('');
        setSuccess('');
        try {
            const response = await ApiService.createHotel(form);
            if (response.statusCode === 200) {
                setSuccess(t(COPY.admin.hotelSaved));
                setForm(emptyHotel);
                await loadHotels();
            } else {
                setError(response.message || t(COPY.admin.saveFail));
            }
        } catch (saveError) {
            setError(saveError.response?.data?.message || saveError.message);
        }
    };

    return (
        <div className="admin-page">
            <h1 className="welcome-message">{t(COPY.admin.hotelsTitle)}</h1>
            <p className="admin-lead">{t(COPY.admin.hotelsLead)}</p>
            {error && <p className="error-message">{error}</p>}
            {success && <p className="success-message">{success}</p>}
            <form className="hotel-create-form" onSubmit={handleSubmit}>
                <input name="name" value={form.name} onChange={handleChange} placeholder={t(COPY.admin.hotelName)} required />
                <input name="city" value={form.city} onChange={handleChange} placeholder={t(COPY.search.city)} required />
                <input name="address" value={form.address} onChange={handleChange} placeholder={t(COPY.common.address)} />
                <button type="submit" className="hotel-action-button">{t(COPY.admin.saveHotel)}</button>
            </form>
            <div className="hotel-list">
                {hotels.map((hotel) => (
                    <article key={hotel.id} className="hotel-card">
                        <div>
                            <h3>{hotel.name}</h3>
                            <p>{[hotel.city, hotel.address].filter(Boolean).join(' · ')}</p>
                            <p>{t(COPY.admin.roomCount, hotel.roomCount || 0)}</p>
                        </div>
                        <button
                            type="button"
                            className="hotel-action-button"
                            onClick={() => navigate(`/admin/add-room?hotelId=${hotel.id}`)}
                        >
                            {t(COPY.listing.addRoom)}
                        </button>
                    </article>
                ))}
            </div>
        </div>
    );
};

export default ManageHotelsPage;
