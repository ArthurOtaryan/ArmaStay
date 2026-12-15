import React, { useCallback, useEffect, useRef, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import ApiService from '../../service/ApiService';
import { COPY } from '../../constants/uiCopy';
import { DATE_LOCALES } from '../../constants/uiLocale';
import { bookingStatusLabel } from '../../service/bookingStatus';
import { listingStayTitle } from '../../constants/propertyKind';
import { useUiLocale } from '../../context/UiLocaleContext';
import '../../styles/common.css';
import '../../styles/messages.css';

function formatStamp(value, locale) {
    if (!value) {
        return '';
    }
    const date = new Date(value);
    if (Number.isNaN(date.getTime())) {
        return '';
    }
    return date.toLocaleString(DATE_LOCALES[locale] || DATE_LOCALES.en, {
        day: 'numeric',
        month: 'short',
        hour: '2-digit',
        minute: '2-digit'
    });
}

function errorText(error) {
    return error?.response?.data?.message || error?.message || '';
}

const MessagesPage = () => {
    const { locale, t } = useUiLocale();
    const [searchParams, setSearchParams] = useSearchParams();
    const isHost = ApiService.isLandlord();
    const requestedId = Number(searchParams.get('thread')) || null;
    const [threads, setThreads] = useState([]);
    const [activeId, setActiveId] = useState(requestedId);
    const [messages, setMessages] = useState([]);
    const [input, setInput] = useState('');
    const [error, setError] = useState(null);
    const [sending, setSending] = useState(false);
    const [mobileShowThread, setMobileShowThread] = useState(Boolean(requestedId));
    const messagesEndRef = useRef(null);
    const sendInFlightRef = useRef(false);
    const activeThread = threads.find((thread) => thread.id === activeId) || null;

    const loadThreads = useCallback(async () => {
        try {
            const response = await ApiService.getHostThreads();
            setThreads(response.hostThreadList || []);
            setError(null);
        } catch (err) {
            setError(errorText(err));
        }
    }, []);

    const loadMessages = useCallback(async (threadId) => {
        try {
            const response = await ApiService.getHostThreadMessages(threadId, 0, 50);
            setMessages(response.hostThreadMessageList || []);
            setError(null);
        } catch (err) {
            setError(errorText(err));
        }
    }, []);

    useEffect(() => {
        loadThreads();
    }, [loadThreads]);

    useEffect(() => {
        if (requestedId && requestedId !== activeId) {
            setActiveId(requestedId);
            setMobileShowThread(true);
        }
    }, [requestedId, activeId]);

    useEffect(() => {
        if (!activeId || sendInFlightRef.current) {
            return undefined;
        }
        loadMessages(activeId);
        return undefined;
    }, [activeId, loadMessages]);

    useEffect(() => {
        const timer = setInterval(() => {
            if (sendInFlightRef.current) {
                return;
            }
            loadThreads();
            if (activeId) {
                loadMessages(activeId);
            }
        }, 4000);
        return () => clearInterval(timer);
    }, [activeId, loadMessages, loadThreads]);

    useEffect(() => {
        const scroller = messagesEndRef.current?.parentElement;
        if (scroller) {
            scroller.scrollTop = scroller.scrollHeight;
        }
    }, [messages]);

    const selectThread = (threadId) => {
        setActiveId(threadId);
        setMobileShowThread(true);
        setSearchParams({ thread: String(threadId) }, { replace: true });
    };

    const backToList = () => {
        setMobileShowThread(false);
        setSearchParams({}, { replace: true });
    };

    const handleSend = async (event) => {
        event.preventDefault();
        const content = input.trim();
        if (!content || !activeId || sending) {
            return;
        }
        sendInFlightRef.current = true;
        setSending(true);
        setError(null);
        try {
            const response = await ApiService.sendHostThreadMessage(activeId, content);
            const saved = response.hostThreadMessage;
            if (saved) {
                setMessages((prev) => (prev.some((message) => message.id === saved.id) ? prev : [...prev, saved]));
            }
            setInput('');
            await loadThreads();
        } catch (err) {
            setError(errorText(err));
        } finally {
            sendInFlightRef.current = false;
            setSending(false);
        }
    };

    const threadTitle = (thread) => listingStayTitle(thread, locale) || thread.peerName || t(COPY.messages.title);

    const bookingLine = (thread) => {
        if (!thread?.bookingConfirmationCode) {
            return '';
        }
        return t(
            COPY.messages.stayLine,
            thread.bookingConfirmationCode,
            bookingStatusLabel(thread.bookingStatus, locale),
            thread.checkInDate,
            thread.checkOutDate
        );
    };

    return (
        <div className="messages-page">
            <div className="messages-header">
                <h1>{t(COPY.messages.title)}</h1>
                <p>{isHost ? t(COPY.messages.leadHost) : t(COPY.messages.leadGuest)}</p>
            </div>

            {error && <p className="error-message">{error}</p>}

            <div className={`messages-layout${mobileShowThread ? ' show-thread' : ' show-list'}`}>
                <aside className="messages-sidebar">
                    {threads.length === 0 ? (
                        <p className="messages-empty">{isHost ? t(COPY.messages.emptyHost) : t(COPY.messages.emptyGuest)}</p>
                    ) : (
                        <ul className="messages-list">
                            {threads.map((thread) => (
                                <li key={thread.id}>
                                    <button
                                        type="button"
                                        className={`messages-item${thread.id === activeId ? ' active' : ''}`}
                                        onClick={() => selectThread(thread.id)}
                                    >
                                        <span className="messages-item-top">
                                            <span className="messages-item-name">{thread.peerName}</span>
                                            {thread.unreadCount > 0 && (
                                                <span className="messages-unread">{thread.unreadCount}</span>
                                            )}
                                        </span>
                                        <span className="messages-item-stay">{threadTitle(thread)}</span>
                                        {thread.bookingStatus && (
                                            <span className="messages-item-booking">
                                                {bookingStatusLabel(thread.bookingStatus, locale)}
                                            </span>
                                        )}
                                        {thread.lastMessage && (
                                            <span className="messages-item-preview">{thread.lastMessage}</span>
                                        )}
                                    </button>
                                </li>
                            ))}
                        </ul>
                    )}
                </aside>

                <section className="messages-panel">
                    <div className="messages-panel-actions">
                        <button type="button" className="messages-back-button" onClick={backToList}>
                            {t(COPY.messages.backToList)}
                        </button>
                        <div className="messages-panel-title">
                            <strong>{activeThread ? activeThread.peerName : t(COPY.messages.title)}</strong>
                            {activeThread && (
                                <Link to={`/room-details-book/${activeThread.roomId}`}>
                                    {threadTitle(activeThread)}
                                </Link>
                            )}
                            {activeThread && bookingLine(activeThread) && (
                                <span className="messages-booking">{bookingLine(activeThread)}</span>
                            )}
                        </div>
                    </div>

                    <div className="messages-stream">
                        {activeId && messages.length === 0 && (
                            <p className="messages-empty">
                                {isHost ? t(COPY.messages.emptyThreadHost) : t(COPY.messages.emptyThreadGuest)}
                            </p>
                        )}
                        {!activeId && (
                            <p className="messages-empty">
                                {threads.length === 0
                                    ? (isHost ? t(COPY.messages.emptyHost) : t(COPY.messages.emptyGuest))
                                    : t(COPY.messages.pick)}
                            </p>
                        )}
                        {messages.map((message) => (
                            message.systemNote && message.eventNoteKind && COPY.messages.eventNote[message.eventNoteKind] ? (
                                <p key={message.id} className="messages-system-note">
                                    {t(
                                        COPY.messages.eventNote[message.eventNoteKind],
                                        message.bookingConfirmationCode,
                                        message.eventTitle,
                                        message.checkInDate,
                                        message.checkOutDate
                                    )}
                                </p>
                            ) : message.systemNote && message.bookingConfirmationCode ? (
                                <p key={message.id} className="messages-system-note">
                                    {t(
                                        COPY.messages.stayLine,
                                        message.bookingConfirmationCode,
                                        bookingStatusLabel(message.bookingStatus, locale),
                                        message.checkInDate,
                                        message.checkOutDate
                                    )}
                                </p>
                            ) : (
                            <div
                                key={message.id}
                                className={`messages-bubble ${message.mine ? 'mine' : 'theirs'}`}
                            >
                                <div className="messages-bubble-role">
                                    {message.mine ? t(COPY.messages.you) : (activeThread?.peerName || '')}
                                </div>
                                <div className="messages-bubble-content">{message.content}</div>
                                <div className="messages-bubble-time">{formatStamp(message.createdAt, locale)}</div>
                            </div>
                            )
                        ))}
                        <div ref={messagesEndRef} />
                    </div>

                    <form className="messages-input-form" onSubmit={handleSend}>
                        <input
                            value={input}
                            onChange={(event) => setInput(event.target.value)}
                            placeholder={t(COPY.messages.placeholder)}
                            maxLength={2000}
                            disabled={!activeId || sending}
                            aria-label={t(COPY.messages.placeholder)}
                        />
                        <button type="submit" disabled={!activeId || sending || !input.trim()}>
                            {t(COPY.messages.send)}
                        </button>
                    </form>
                </section>
            </div>
        </div>
    );
};

export default MessagesPage;
