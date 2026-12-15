import React from 'react';
import { useLocation } from 'react-router-dom';
import { COPY } from '../../constants/uiCopy';
import { useUiLocale } from '../../context/UiLocaleContext';

function CrashNotice() {
    const { t } = useUiLocale();
    return (
        <div className="page-crash" role="alert">
            <h2>{t(COPY.common.crashTitle)}</h2>
            <p>{t(COPY.common.crashHint)}</p>
            <button type="button" onClick={() => window.location.reload()}>{t(COPY.common.reload)}</button>
            <a href="/home">{t(COPY.common.home)}</a>
        </div>
    );
}

/** Catches a render error, so the rest of the site keeps working. `fallback` replaces the full-page notice. */
export class ErrorBoundary extends React.Component {
    constructor(props) {
        super(props);
        this.state = { failed: false };
    }

    static getDerivedStateFromError() {
        return { failed: true };
    }

    componentDidCatch(error, info) {
        console.error('Page crashed:', error, info?.componentStack);
    }

    render() {
        return this.state.failed ? (this.props.fallback || <CrashNotice />) : this.props.children;
    }
}

/** Remounts the boundary on navigation, so leaving a broken page clears the error. */
export default function RouteErrorBoundary({ children }) {
    const { pathname } = useLocation();
    return <ErrorBoundary key={pathname}>{children}</ErrorBoundary>;
}
