import React from 'react';

const Pagination = ({ roomsPerPage, totalRooms, itemsPerPage, totalItems, currentPage, paginate }) => {
  const perPage = roomsPerPage || itemsPerPage || 1;
  const total = totalRooms ?? totalItems ?? 0;
  const totalPages = Math.ceil(total / perPage);

  if (totalPages <= 1) {
    return null;
  }

  const windowSize = 5;
  let start = Math.max(1, currentPage - 2);
  let end = Math.min(totalPages, start + windowSize - 1);
  start = Math.max(1, end - windowSize + 1);
  const pageNumbers = [];
  for (let i = start; i <= end; i += 1) {
    pageNumbers.push(i);
  }

  return (
    <div className="pagination-nav">
      <ul className="pagination-ul">
        {currentPage > 1 && (
          <li className="pagination-li">
            <button
              type="button"
              onClick={() => paginate(currentPage - 1)}
              className="pagination-button"
              aria-label="Previous page"
            >
              ‹
            </button>
          </li>
        )}
        {start > 1 && (
          <li className="pagination-li">
            <button type="button" onClick={() => paginate(1)} className="pagination-button">
              1
            </button>
          </li>
        )}
        {start > 2 && (
          <li className="pagination-li pagination-ellipsis" aria-hidden="true">…</li>
        )}
        {pageNumbers.map((number) => (
          <li key={number} className="pagination-li">
            <button
              type="button"
              onClick={() => paginate(number)}
              className={`pagination-button ${currentPage === number ? 'current-page' : ''}`}
            >
              {number}
            </button>
          </li>
        ))}
        {end < totalPages - 1 && (
          <li className="pagination-li pagination-ellipsis" aria-hidden="true">…</li>
        )}
        {end < totalPages && (
          <li className="pagination-li">
            <button type="button" onClick={() => paginate(totalPages)} className="pagination-button">
              {totalPages}
            </button>
          </li>
        )}
        {currentPage < totalPages && (
          <li className="pagination-li">
            <button
              type="button"
              onClick={() => paginate(currentPage + 1)}
              className="pagination-button"
              aria-label="Next page"
            >
              ›
            </button>
          </li>
        )}
      </ul>
    </div>
  );
};

export default Pagination;
