import React, { useCallback, useEffect, useState, useRef } from 'react';
import { Link, useLocation } from 'react-router-dom';
import ApiService from '../../service/ApiService';
import { takeChatDraft } from '../../service/chatDraft';
import { COPY } from '../../constants/uiCopy';
import { useUiLocale } from '../../context/UiLocaleContext';
import '../../styles/common.css';
import '../../styles/chat.css';

const ROOM_LINK_PATTERN = /\[([^\]]+)]\((\/room-details-book\/\d+(?:\?event=\d+)?|\/route\?[^)\s]+)\)|(\/room-details-book\/\d+(?:\?event=\d+)?)/g;

const renderMessageContent = (content, openLabel) => {
    if (!content) {
        return null;
    }

    const nodes = [];
    let lastIndex = 0;
    let match;
    const pattern = new RegExp(ROOM_LINK_PATTERN.source, 'g');

    while ((match = pattern.exec(content)) !== null) {
        if (match.index > lastIndex) {
            nodes.push(content.slice(lastIndex, match.index));
        }

        const label = match[1] || openLabel;
        const path = match[2] || match[3];
        nodes.push(
            <Link key={`${path}-${match.index}`} className="chat-room-link" to={path}>
                {label}
            </Link>
        );
        lastIndex = match.index + match[0].length;
    }

    if (lastIndex < content.length) {
        nodes.push(content.slice(lastIndex));
    }

    return nodes;
};

const ChatPage = () => {
    const { t } = useUiLocale();
    const [conversations, setConversations] = useState([]);
    const [activeConversationId, setActiveConversationId] = useState(null);
    const [messages, setMessages] = useState([]);
    const [input, setInput] = useState('');
    const [error, setError] = useState(null);
    // The conversation whose reply is being written; only that one has its input locked.
    const [pendingConversationId, setPendingConversationId] = useState(null);
    const [creating, setCreating] = useState(false);
    const [mobileShowThread, setMobileShowThread] = useState(false);
    const messagesEndRef = useRef(null);
    const location = useLocation();
    const activeIdRef = useRef(null);
    // 'new' while a conversation is being created for a message, then its id, until the reply is complete.
    const inFlightRef = useRef(null);
    const leftDuringReplyRef = useRef(false);
    const startedRef = useRef(false);
    activeIdRef.current = activeConversationId;
    const loading = creating || (pendingConversationId !== null && pendingConversationId === activeConversationId);

    const loadConversations = useCallback(async (openLatest = true) => {
        try {
            setError(null);
            const response = await ApiService.getChatConversations();
            const list = response.conversationList || [];
            setConversations(list);
            setActiveConversationId((current) => {
                if (current || list.length === 0 || !openLatest) {
                    return current;
                }
                return list[0].id;
            });
        } catch (err) {
            setError(err.response?.data?.message || err.message);
        }
    }, []);

    const loadMessages = useCallback(async (conversationId) => {
        try {
            setError(null);
            const response = await ApiService.getChatMessages(conversationId, 0, 50);
            const visibleMessages = (response.chatMessageList || []).filter(
                (message) => message.role === 'USER' || message.role === 'ASSISTANT'
            );
            // A late answer for a conversation the user has already left must not replace the one on screen.
            if (activeIdRef.current === conversationId) {
                setMessages(visibleMessages);
            }
        } catch (err) {
            setError(err.response?.data?.message || err.message);
        }
    }, []);

    const sendTextRef = useRef(null);
    useEffect(() => {
        // Runs once: in development React starts effects twice, and a second run used to open the latest (old)
        // conversation while the home page's request was still being sent.
        if (startedRef.current) {
            return;
        }
        startedRef.current = true;
        const draft = takeChatDraft();
        const askedId = Number(location.state?.conversationId) || null;
        if (!draft) {
            if (askedId) {
                activeIdRef.current = askedId;
                setActiveConversationId(askedId);
                setMobileShowThread(true);
            }
            loadConversations();
            return;
        }
        // The request from the home page opens its own conversation, so no older one is selected here.
        inFlightRef.current = 'new';
        loadConversations(false).then(() => sendTextRef.current(draft, true));
    }, [loadConversations, location.state]);

    useEffect(() => {
        if (!activeConversationId) {
            return;
        }
        if (inFlightRef.current && inFlightRef.current === activeConversationId) {
            return; // its messages are on screen and the reply is being written into them
        }
        if (inFlightRef.current) {
            leftDuringReplyRef.current = true;
        }
        loadMessages(activeConversationId);
    }, [activeConversationId, loadMessages]);

    useEffect(() => {
        const scroller = messagesEndRef.current?.parentElement;
        if (scroller) {
            scroller.scrollTop = scroller.scrollHeight;
        }
    }, [messages, loading]);

    const handleNewConversation = async () => {
        if (creating) {
            return;
        }
        try {
            setError(null);
            setCreating(true);
            const response = await ApiService.createChatConversation('Hotel search');
            if (response.conversation) {
                setConversations((prev) => [response.conversation, ...prev]);
                activeIdRef.current = response.conversation.id;
                setActiveConversationId(response.conversation.id);
                setMessages([]);
                setInput('');
                setMobileShowThread(true);
            }
        } catch (err) {
            setError(err.response?.data?.message || err.message);
        } finally {
            setCreating(false);
        }
    };

    const handleSend = async (event) => {
        event.preventDefault();
        if (!input.trim() || loading) {
            return;
        }
        await sendText(input.trim(), false);
    };

    const sendText = async (text, inNewConversation) => {
        let conversationId = inNewConversation ? null : activeConversationId;
        let sent = false;
        const isShown = () => activeIdRef.current === conversationId;

        inFlightRef.current = conversationId || 'new';
        leftDuringReplyRef.current = false;
        try {
            setError(null);

            if (!conversationId) {
                setCreating(true);
                const created = await ApiService.createChatConversation('Hotel search');
                conversationId = created.conversation?.id;
                if (!conversationId) {
                    throw new Error('Failed to create conversation');
                }
                inFlightRef.current = conversationId;
                setConversations((prev) => [created.conversation, ...prev]);
                activeIdRef.current = conversationId;
                setActiveConversationId(conversationId);
                setMessages([]);
                setCreating(false);
            }
            setPendingConversationId(conversationId);

            setMobileShowThread(true);

            const userMessage = {
                id: Date.now(),
                role: 'USER',
                content: text,
                createdAt: new Date().toISOString()
            };
            const draftId = `draft-${userMessage.id}`;
            setMessages((prev) => [...prev, userMessage, { id: draftId, role: 'ASSISTANT', content: '' }]);
            setInput('');
            sent = true;

            const chatMessage = await ApiService.sendChatMessageStream(
                conversationId,
                userMessage.content,
                (delta) => {
                    if (!isShown()) {
                        return; // the user opened another conversation; this one is reloaded on return
                    }
                    setMessages((prev) => prev.map((message) => (
                        message.id === draftId
                            ? { ...message, content: `${message.content || ''}${delta}` }
                            : message
                    )));
                }
            );
            if (isShown() && leftDuringReplyRef.current) {
                loadMessages(conversationId);
            } else if (chatMessage && isShown()) {
                setMessages((prev) => prev.map((message) => (message.id === draftId ? chatMessage : message)));
            }
            setConversations((prev) => prev.map((conversation) => (
                conversation.id === conversationId
                    ? { ...conversation, updatedAt: new Date().toISOString() }
                    : conversation
            )));
        } catch (err) {
            if (!sent && (!conversationId || isShown())) {
                setInput(text);
            }
            const timedOut = err.name === 'TimeoutError' || err.code === 'ECONNABORTED';
            setError(timedOut
                ? 'The assistant took too long. Please try again.'
                : (err.response?.data?.message || err.message));
        } finally {
            if (inFlightRef.current === conversationId || inFlightRef.current === 'new') {
                inFlightRef.current = null;
                leftDuringReplyRef.current = false;
            }
            setCreating(false);
            setPendingConversationId((current) => (current === conversationId ? null : current));
        }
    };

    sendTextRef.current = sendText;

    const handleDeleteConversation = async () => {
        if (!activeConversationId) {
            return;
        }
        const confirmed = window.confirm('Delete this conversation?');
        if (!confirmed) {
            return;
        }

        try {
            await ApiService.deleteChatConversation(activeConversationId);
            setActiveConversationId(null);
            setMessages([]);
            setMobileShowThread(false);
            await loadConversations();
        } catch (err) {
            setError(err.response?.data?.message || err.message);
        }
    };

    const activeConversation = conversations.find(
        (conversation) => conversation.id === activeConversationId
    );

    return (
        <div className="chat-page">
            <div className="chat-header">
                <h1>{t(COPY.chat.title)}</h1>
                <p>{t(COPY.chat.lead)}</p>
                <p className="chat-privacy-note">{t(COPY.chat.privacy)}</p>
            </div>

            {error && <p className="error-message">{error}</p>}

            <div className={`chat-layout${mobileShowThread ? ' show-thread' : ' show-list'}`}>
                <aside className="chat-sidebar">
                    <button type="button" className="chat-new-button" onClick={handleNewConversation} disabled={creating}>
                        {t(COPY.chat.newConv)}
                    </button>
                    {conversations.length === 0 ? (
                        <p className="chat-conversation-empty">{t(COPY.chat.emptyConv)}</p>
                    ) : (
                        <ul className="chat-conversation-list">
                            {conversations.map((conversation) => (
                                <li key={conversation.id}>
                                    <button
                                        type="button"
                                        className={`chat-conversation-item ${
                                            conversation.id === activeConversationId ? 'active' : ''
                                        }`}
                                        onClick={() => {
                                            setActiveConversationId(conversation.id);
                                            setMobileShowThread(true);
                                        }}
                                    >
                                        {conversation.title || t(COPY.chat.conversationN, conversation.id)}
                                    </button>
                                </li>
                            ))}
                        </ul>
                    )}
                </aside>

                <section className="chat-panel">
                    <div className="chat-panel-actions">
                        <button
                            type="button"
                            className="chat-back-button"
                            onClick={() => setMobileShowThread(false)}
                        >
                            {t(COPY.chat.backToList)}
                        </button>
                        <p className="chat-panel-title">
                            {activeConversation?.title || t(COPY.chat.newConv)}
                        </p>
                        {activeConversationId && (
                            <button type="button" className="chat-delete-button" onClick={handleDeleteConversation}>
                                {t(COPY.common.delete)}
                            </button>
                        )}
                    </div>

                    <div className="chat-messages">
                        {messages.length === 0 && !loading && (
                            <p className="chat-empty">
                                {t(COPY.chat.hint)}
                            </p>
                        )}
                        {messages.map((message) => (
                            <div
                                key={`${message.id}-${message.createdAt}`}
                                className={`chat-message ${message.role === 'USER' ? 'user' : 'assistant'}`}
                            >
                                <div className="chat-message-role">{message.role === 'USER' ? t(COPY.chat.you) : t(COPY.chat.assistant)}</div>
                                <div className="chat-message-content">{renderMessageContent(message.content, t(COPY.chat.openRoom))}</div>
                            </div>
                        ))}
                        <div ref={messagesEndRef} />
                    </div>

                    <form className="chat-input-form" onSubmit={handleSend}>
                        <input
                            type="text"
                            value={input}
                            onChange={(e) => setInput(e.target.value)}
                            placeholder={t(COPY.chat.placeholder)}
                            maxLength={2000}
                            disabled={loading}
                        />
                        <button type="submit" disabled={loading || !input.trim()}>
                            {t(COPY.chat.send)}
                        </button>
                    </form>
                </section>
            </div>
        </div>
    );
};

export default ChatPage;
