import React, { useState, useEffect, useCallback } from 'react';
import { useNavigate } from 'react-router-dom';
import ApiService from '../../service/ApiService';
import Pagination from '../common/Pagination';
import { COPY } from '../../constants/uiCopy';
import { useUiLocale } from '../../context/UiLocaleContext';
import '../../styles/admin.css';
import StatusPill from '../common/StatusPill';

const ManageBookingsPage = () => {
    const { t, locale } = useUiLocale();
    const [bookings, setBookings] = useState([]);
    const [filteredBookings, setFilteredBookings] = useState([]);
    const [searchTerm, setSearchTerm] = useState('');
    const [currentPage, setCurrentPage] = useState(1);
    const [bookingsPerPage] = useState(6);
    const navigate = useNavigate();

    const filterBookings = useCallback((term) => {
        if (term === '') {
            setFilteredBookings(bookings);
        } else {
            const filtered = bookings.filter((booking) =>
                booking.bookingConfirmationCode && booking.bookingConfirmationCode.toLowerCase().includes(term.toLowerCase())
            );
            setFilteredBookings(filtered);
        }
        setCurrentPage(1);
    }, [bookings]);

    useEffect(() => {
        const fetchBookings = async () => {
            try {
                const response = await ApiService.getAllBookings();
                const allBookings = response.bookingList;
                setBookings(allBookings);
                setFilteredBookings(allBookings);
            } catch (error) {
                console.error('Error fetching bookings:', error.message);
            }
        };

        fetchBookings();
    }, []);

    useEffect(() => {
        filterBookings(searchTerm);
    }, [searchTerm, filterBookings]);

    const handleSearchChange = (e) => {
        setSearchTerm(e.target.value);
    };

    const indexOfLastBooking = currentPage * bookingsPerPage;
    const indexOfFirstBooking = indexOfLastBooking - bookingsPerPage;
    const currentBookings = filteredBookings.slice(indexOfFirstBooking, indexOfLastBooking);

    const paginate = (pageNumber) => setCurrentPage(pageNumber);

    return (
        <div className="bookings-page">
            <h1>{t(COPY.admin.allBookings)}</h1>
            <div className="bookings-search">
                <label htmlFor="booking-code-filter">{t(COPY.admin.filterCode)}</label>
                <input
                    id="booking-code-filter"
                    type="text"
                    value={searchTerm}
                    onChange={handleSearchChange}
                    placeholder={t(COPY.admin.enterCode)}
                />
            </div>

            <div className="booking-results">
                {currentBookings.map((booking) => (
                    <article key={booking.id} className="booking-result-item">
                        <h3>{booking.bookingConfirmationCode}</h3>
                        <dl>
                            <div>
                                <dt>{t(COPY.common.status)}</dt>
                                <dd><StatusPill status={booking.status} locale={locale} /></dd>
                            </div>
                            <div>
                                <dt>{t(COPY.search.checkIn)}</dt>
                                <dd>{booking.checkInDate}</dd>
                            </div>
                            <div>
                                <dt>{t(COPY.search.checkOut)}</dt>
                                <dd>{booking.checkOutDate}</dd>
                            </div>
                            <div>
                                <dt>{t(COPY.booking.totalGuests)}</dt>
                                <dd>{booking.totalNumOfGuest}</dd>
                            </div>
                        </dl>
                        <button
                            type="button"
                            onClick={() => navigate(`/admin/edit-booking/${booking.bookingConfirmationCode}`)}
                        >{t(COPY.admin.manageBooking)}</button>
                    </article>
                ))}
            </div>

            <Pagination
                roomsPerPage={bookingsPerPage}
                totalRooms={filteredBookings.length}
                currentPage={currentPage}
                paginate={paginate}
            />
        </div>
    );
};

export default ManageBookingsPage;
