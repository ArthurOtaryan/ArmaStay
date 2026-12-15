import React, { useState, useRef, useEffect } from 'react';
import { Link, useNavigate, useLocation } from 'react-router-dom';
import ApiService from '../../service/ApiService';
import { COPY } from '../../constants/uiCopy';
import { useUiLocale } from '../../context/UiLocaleContext';
import './AiChatWidget.css';

/* ── same link renderer as ChatPage ── */
const ROOM_LINK_RE = /\[([^\]]+)]\((\/room-details-book\/\d+(?:\?event=\d+)?|\/route\?[^)\s]+)\)|(\/room-details-book\/\d+(?:\?event=\d+)?)/g;
export function renderContent(text, openLabel) {
  if (!text) return null;
  const nodes = [];
  let last = 0;
  let m;
  const re = new RegExp(ROOM_LINK_RE.source, 'g');
  while ((m = re.exec(text)) !== null) {
    if (m.index > last) nodes.push(text.slice(last, m.index));
    const label = m[1] || openLabel;
    const path  = m[2] || m[3];
    nodes.push(<Link key={path + m.index} className="wchat-room-link" to={path}>{label}</Link>);
    last = m.index + m[0].length;
  }
  if (last < text.length) nodes.push(text.slice(last));
  return nodes;
}

export default function AiChatWidget() {
  const { t } = useUiLocale();
  const isLandlord = ApiService.isLandlord();
  const [open, setOpen]           = useState(false);
  const [messages, setMessages]   = useState([]);
  const [input, setInput]         = useState('');
  const [loading, setLoading]     = useState(false);
  const [convId, setConvId]       = useState(null);
  const [error, setError]         = useState(null);
  const bottomRef = useRef(null);
  const navigate  = useNavigate();
  const location  = useLocation();

  const isAuth = ApiService.isAuthenticated();

  /* auto-scroll */
  useEffect(() => {
    const scroller = bottomRef.current?.parentElement;
    if (scroller) {
      scroller.scrollTop = scroller.scrollHeight;
    }
  }, [messages, loading]);

  /* open: если не залогинен → редирект на login */
  function handleToggle() {
    if (!isAuth) {
      navigate('/login');
      return;
    }
    setOpen(o => !o);
  }

  /* send */
  async function handleSend(e) {
    e.preventDefault();
    const text = input.trim();
    if (!text || loading) return;

    setLoading(true);
    setError(null);
    const userId = Date.now();
    const draftId = `draft-${userId}`;
    setMessages(prev => [...prev, { role: 'USER', content: text, id: userId }, { role: 'ASSISTANT', content: '', id: draftId }]);
    setInput('');

    try {
      let cid = convId;
      if (!cid) {
        const res = await ApiService.createChatConversation('Widget chat');
        cid = res.conversation?.id;
        setConvId(cid);
      }
      const chatMessage = await ApiService.sendChatMessageStream(cid, text, (delta) => {
        setMessages(prev => prev.map((message) => (
          message.id === draftId ? { ...message, content: `${message.content || ''}${delta}` } : message
        )));
      });
      if (chatMessage) {
        setMessages(prev => prev.map((message) => (message.id === draftId ? chatMessage : message)));
      }
    } catch (err) {
      const timedOut = err.name === 'TimeoutError';
      setError(timedOut ? 'The assistant took too long. Please try again.' : (err.response?.data?.message || err.message || 'Error'));
    } finally {
      setLoading(false);
    }
  }

  /* start over: the next message opens a new conversation */
  function startNew() {
    if (loading) return;
    setConvId(null);
    setMessages([]);
    setInput('');
    setError(null);
  }

  /* open full ChatPage on this widget's conversation, not on the latest one */
  function goFull() {
    setOpen(false);
    navigate('/chat', convId ? { state: { conversationId: convId } } : undefined);
  }

  if (isLandlord || location.pathname === '/chat' || location.pathname === '/messages') {
    return null;
  }

  return (
    <>
      <button
        className="wchat-fab"
        onClick={handleToggle}
        title={t(COPY.chat.open)}
        aria-label={t(COPY.chat.open)}
      >
        <i className="fas fa-comment-dots" aria-hidden="true"></i>
      </button>

      {open && (
        <div className="wchat-window">
          <div className="wchat-header">
            <span>{t(COPY.chat.title)}</span>
            <div className="wchat-header-actions">
              <button onClick={startNew} title={t(COPY.chat.newConv)} aria-label={t(COPY.chat.newConv)}
                className="wchat-new" disabled={loading}>＋</button>
              <button onClick={goFull} title={t(COPY.chat.full)} className="wchat-expand">⛶</button>
              <button onClick={() => setOpen(false)} className="wchat-close">✕</button>
            </div>
          </div>

          <div className="wchat-messages">
            {messages.length === 0 && !loading && (
              <>
                <p className="wchat-hint">{t(COPY.chat.widgetHint)}</p>
                <p className="wchat-hint">{t(COPY.chat.privacy)}</p>
              </>
            )}
            {messages.map((msg) => (
              <div key={msg.id} className={`wchat-msg ${msg.role === 'USER' ? 'user' : 'ai'}`}>
                <div className="wchat-msg-role">{msg.role === 'USER' ? t(COPY.chat.you) : 'AI'}</div>
                <div className="wchat-msg-body">{renderContent(msg.content, t(COPY.chat.openRoom))}</div>
              </div>
            ))}
            {error && <p className="wchat-error">{error}</p>}
            <div ref={bottomRef} />
          </div>

          <form className="wchat-form" onSubmit={handleSend}>
            <input
              value={input}
              onChange={e => setInput(e.target.value)}
              placeholder={t(COPY.chat.placeholder)}
              disabled={loading}
              maxLength={2000}
            />
            <button type="submit" disabled={loading || !input.trim()}>➤</button>
          </form>
        </div>
      )}
    </>
  );
}
