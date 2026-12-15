import React from 'react';

const StatusNotice = ({
    kind = 'empty',
    title,
    hint,
    actionLabel,
    onAction
}) => (
    <div
        className={`status-notice status-notice-${kind}`}
        role={kind === 'error' ? 'alert' : 'status'}
    >
        {kind === 'loading' && <div className="loading-spinner" aria-hidden="true" />}
        {title ? <p className="status-notice-title">{title}</p> : null}
        {hint ? <p className="status-notice-hint">{hint}</p> : null}
        {onAction && actionLabel ? (
            <button type="button" className="status-notice-action" onClick={onAction}>
                {actionLabel}
            </button>
        ) : null}
    </div>
);

export default StatusNotice;
