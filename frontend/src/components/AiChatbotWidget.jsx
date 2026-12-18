 import { useState, useEffect, useRef, useMemo } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import { API_BASE_URL, emitKuizuDataUpdated } from '../api/config';
import './AiChatbotWidget.css';

const STORAGE_LLM_KEY = 'kuizu_ai_llm_config';

function formatMessageLine(line, idx) {
  // Lightweight inline markdown: **bold** and `code`
  const parts = [];
  let remaining = line;
  let key = 0;
  const regex = /(\*\*[^*]+\*\*|`[^`]+`|\*[^*]+\*)/g;
  let lastIdx = 0;
  let match;
  while ((match = regex.exec(remaining)) !== null) {
    if (match.index > lastIdx) {
      parts.push(<span key={key++}>{remaining.slice(lastIdx, match.index)}</span>);
    }
    const token = match[0];
    if (token.startsWith('**')) {
      parts.push(<strong key={key++}>{token.slice(2, -2)}</strong>);
    } else if (token.startsWith('`')) {
      parts.push(<code key={key++} className="ai-inline-code">{token.slice(1, -1)}</code>);
    } else if (token.startsWith('*')) {
      parts.push(<em key={key++}>{token.slice(1, -1)}</em>);
    }
    lastIdx = regex.lastIndex;
  }
  if (lastIdx < remaining.length) {
    parts.push(<span key={key}>{remaining.slice(lastIdx)}</span>);
  }
  return <div key={idx} className="ai-msg-line">{parts.length ? parts : '\u00A0'}</div>;
}

const AiChatbotWidget = () => {
  const location = useLocation();
  const navigate = useNavigate();
  const [isOpen, setIsOpen] = useState(false);
  const [showSettings, setShowSettings] = useState(false);
  const [input, setInput] = useState('');
  const [loading, setLoading] = useState(false);
  const [activeMode, setActiveMode] = useState('LOCAL');
  const [messages, setMessages] = useState([]);

  const [llmConfig, setLlmConfig] = useState(() => {
    try {
      const saved = localStorage.getItem(STORAGE_LLM_KEY);
      return saved ? JSON.parse(saved) : { provider: 'auto', apiKey: '', model: '', baseUrl: '' };
    } catch {
      return { provider: 'auto', apiKey: '', model: '', baseUrl: '' };
    }
  });

  const messagesEndRef = useRef(null);

  const routeInfo = useMemo(() => {
    const path = location.pathname;
    const isQuizAttempt = /^\/exam\/[^/]+\/attempt/.test(path);
    const isAdminRoute = path.startsWith('/admin') && !path.startsWith('/admin/login') && !path.startsWith('/admin/signup');
    const isAdminAuth = Boolean(localStorage.getItem('adminAuth'));
    const isStudentResult = path.startsWith('/exam/result');

    let examId = null;
    const qMatch = path.match(/^\/admin\/exam\/(\d+)\/questions/);
    const rMatch = path.match(/^\/admin\/results\/(\d+)/);
    if (qMatch) examId = parseInt(qMatch[1], 10);
    if (rMatch) examId = parseInt(rMatch[1], 10);

    let resultId = null;
    let studentId = localStorage.getItem('studentId') ? parseInt(localStorage.getItem('studentId'), 10) : null;
    try {
      const storedRes = sessionStorage.getItem('kuizu_last_result');
      if (storedRes) {
        const parsed = JSON.parse(storedRes);
        if (parsed?.result?.id) resultId = parsed.result.id;
        if (parsed?.result?.student?.id) studentId = parsed.result.student.id;
      }
    } catch {
      // ignore
    }

    const visible = !isQuizAttempt && ((isAdminRoute && isAdminAuth) || isStudentResult);
    const role = isStudentResult ? 'STUDENT' : 'ADMIN';

    return { visible, role, examId, resultId, studentId, path };
  }, [location.pathname]);

  const { visible, role } = routeInfo;
  useEffect(() => {
    if (!visible) return;
    setMessages((prev) => {
      if (prev.length > 0) return prev;
      return [
        {
          role: 'assistant',
          content:
            role === 'STUDENT'
              ? 'Hi! I am your **Kuizu Study Coach**. Ask me why any answer was incorrect, or ask for a **personalized study plan** based on your quiz results.'
              : 'Hi! I am **Kuizu AI Assistant**. I can create/configure exams, generate or bulk-import questions, adjust difficulty, and run class or student analytics.',
          followUps:
            role === 'STUDENT'
              ? ['Explain all my incorrect answers', 'Generate a personalized study plan']
              : [
                  'List all exams',
                  "Create a new 30-minute exam titled 'Advanced CSS & Grid' with description 'Midterm assessment'",
                  'Generate 5 multiple-choice questions about React state management'
                ]
        }
      ];
    });
  }, [visible, role]);

  useEffect(() => {
    messagesEndRef.current?.scrollIntoView({ behavior: 'smooth' });
  }, [messages, loading, isOpen]);

  useEffect(() => {
    try {
      localStorage.setItem(STORAGE_LLM_KEY, JSON.stringify(llmConfig));
    } catch {
      // ignore
    }
  }, [llmConfig]);

  const sendMessage = async (textOverride) => {
    const prompt = (textOverride ?? input).trim();
    if (!prompt || loading) return;

    const userMsg = { role: 'user', content: prompt };
    const nextMessages = [...messages, userMsg];
    setMessages(nextMessages);
    if (textOverride === undefined) setInput('');
    setLoading(true);

    try {
      const historyPayload = nextMessages.slice(-8).map((m) => ({ role: m.role, content: m.content }));
      const response = await fetch(`${API_BASE_URL}/ai/chat`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          role: routeInfo.role,
          message: prompt,
          history: historyPayload,
          context: {
            examId: routeInfo.examId,
            resultId: routeInfo.resultId,
            studentId: routeInfo.studentId
          },
          llmConfig
        })
      });

      if (!response.ok) {
        throw new Error(`HTTP ${response.status}`);
      }
      const data = await response.json();
      setActiveMode(data.mode || 'LOCAL');
      setMessages((prev) => [
        ...prev,
        {
          role: 'assistant',
          content: data.reply || 'Done.',
          actions: data.actionsExecuted || [],
          navigateTo: data.navigateTo || null,
          followUps: data.suggestedFollowUps || []
        }
      ]);
      if (data.dataChanged) {
        emitKuizuDataUpdated();
      }
      if (data.navigateTo && data.navigateTo !== routeInfo.path) {
        navigate(data.navigateTo);
      }
    } catch {
      setMessages((prev) => [
        ...prev,
        {
          role: 'assistant',
          content: '⚠️ Unable to reach Kuizu AI backend. Make sure the Spring Boot server is running on port 8080.'
        }
      ]);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    const handler = (e) => {
      const prompt = e.detail?.prompt;
      setIsOpen(true);
      if (prompt) {
        sendMessage(prompt);
      }
    };
    window.addEventListener('kuizu:ask-ai', handler);
    return () => window.removeEventListener('kuizu:ask-ai', handler);
  });

  if (!routeInfo.visible) return null;

  const quickChips =
    routeInfo.role === 'STUDENT'
      ? ['Explain my incorrect answers', 'Generate a personalized study plan', 'Review my quiz']
      : routeInfo.examId
      ? [
          'Generate 5 multiple-choice questions about React state management',
          'Make the questions harder',
          'How did the class perform on this exam?',
          'Which questions did students struggle with the most?'
        ]
      : [
          'List all exams',
          "Create a new 30-minute exam titled 'Advanced CSS & Grid' with description 'Midterm assessment'",
          'Generate 5 multiple-choice questions about Java Spring Boot'
        ];

  return (
    <div className="kuizu-ai-root">
      {isOpen && (
        <div className="kuizu-ai-panel" role="dialog" aria-label="Kuizu AI Assistant">
          <div className="kuizu-ai-header">
            <div className="kuizu-ai-title-wrap">
              <div className="kuizu-ai-avatar">AI</div>
              <div>
                <div className="kuizu-ai-title">
                  {routeInfo.role === 'STUDENT' ? 'Kuizu Study Coach' : 'Kuizu AI Assistant'}
                </div>
                <div className="kuizu-ai-subtitle">
                  Mode: {activeMode === 'LOCAL' ? 'Built-in Engine' : activeMode}
                  {routeInfo.examId ? ` • Exam #${routeInfo.examId}` : ''}
                </div>
              </div>
            </div>
            <div className="kuizu-ai-header-actions">
              <button
                type="button"
                className="kuizu-ai-icon-btn"
                title="AI Provider Settings"
                onClick={() => setShowSettings((s) => !s)}
              >
                ⚙️
              </button>
              <button
                type="button"
                className="kuizu-ai-icon-btn"
                title="Clear Chat"
                onClick={() => setMessages([])}
              >
                🗑️
              </button>
              <button
                type="button"
                className="kuizu-ai-icon-btn"
                title="Minimize"
                onClick={() => setIsOpen(false)}
              >
                ✕
              </button>
            </div>
          </div>

          {showSettings && (
            <div className="kuizu-ai-settings">
              <div className="kuizu-ai-settings-row">
                <label>Provider</label>
                <select
                  value={llmConfig.provider}
                  onChange={(e) => setLlmConfig({ ...llmConfig, provider: e.target.value })}
                >
                  <option value="auto">Auto (Built-in Local / Server Default)</option>
                  <option value="local">Built-in Local (Zero-Key)</option>
                  <option value="gemini">Google Gemini</option>
                  <option value="openai">OpenAI / Compatible</option>
                </select>
              </div>
              {(llmConfig.provider === 'gemini' || llmConfig.provider === 'openai') && (
                <>
                  <div className="kuizu-ai-settings-row">
                    <label>API Key</label>
                    <input
                      type="password"
                      placeholder="Paste API key (stored in browser)"
                      value={llmConfig.apiKey}
                      onChange={(e) => setLlmConfig({ ...llmConfig, apiKey: e.target.value })}
                    />
                  </div>
                  <div className="kuizu-ai-settings-row">
                    <label>Model</label>
                    <input
                      type="text"
                      placeholder={llmConfig.provider === 'gemini' ? 'gemini-2.5-flash' : 'gpt-4o-mini'}
                      value={llmConfig.model}
                      onChange={(e) => setLlmConfig({ ...llmConfig, model: e.target.value })}
                    />
                  </div>
                  {llmConfig.provider === 'openai' && (
                    <div className="kuizu-ai-settings-row">
                      <label>Base URL</label>
                      <input
                        type="text"
                        placeholder="https://api.openai.com/v1"
                        value={llmConfig.baseUrl}
                        onChange={(e) => setLlmConfig({ ...llmConfig, baseUrl: e.target.value })}
                      />
                    </div>
                  )}
                </>
              )}
              <button
                type="button"
                className="kuizu-ai-settings-done"
                onClick={() => setShowSettings(false)}
              >
                Save & Close
              </button>
            </div>
          )}

          <div className="kuizu-ai-messages">
            {messages.map((m, idx) => (
              <div key={idx} className={`kuizu-ai-msg ${m.role === 'user' ? 'user' : 'assistant'}`}>
                <div className="kuizu-ai-bubble">
                  {m.content.split('\n').map((line, lIdx) => formatMessageLine(line, lIdx))}
                  {(m.actions?.length > 0 || m.navigateTo) && (
                    <div className="kuizu-ai-actions-log">
                      {m.actions?.map((a, aIdx) => (
                        <span key={aIdx} className={`kuizu-ai-action-pill ${a.success ? 'ok' : 'err'}`}>
                          {a.success ? '✓' : '!'} {a.tool}
                        </span>
                      ))}
                      {m.navigateTo && (
                        <span className="kuizu-ai-action-pill ok">
                          🧭 {m.navigateTo}
                        </span>
                      )}
                    </div>
                  )}
                </div>
                {m.role === 'assistant' && m.followUps && m.followUps.length > 0 && idx === messages.length - 1 && (
                  <div className="kuizu-ai-followups">
                    {m.followUps.map((f, fIdx) => (
                      <button
                        key={fIdx}
                        type="button"
                        className="kuizu-ai-chip"
                        onClick={() => sendMessage(f)}
                      >
                        {f}
                      </button>
                    ))}
                  </div>
                )}
              </div>
            ))}
            {loading && (
              <div className="kuizu-ai-msg assistant">
                <div className="kuizu-ai-bubble kuizu-ai-typing">Thinking & querying Kuizu...</div>
              </div>
            )}
            <div ref={messagesEndRef} />
          </div>

          <div className="kuizu-ai-chips-bar">
            {quickChips.map((chip, idx) => (
              <button
                key={idx}
                type="button"
                className="kuizu-ai-chip"
                onClick={() => sendMessage(chip)}
                disabled={loading}
              >
                {chip}
              </button>
            ))}
          </div>

          <form
            className="kuizu-ai-input-bar"
            onSubmit={(e) => {
              e.preventDefault();
              sendMessage();
            }}
          >
            <textarea
              rows={2}
              value={input}
              onChange={(e) => setInput(e.target.value)}
              onKeyDown={(e) => {
                if (e.key === 'Enter' && !e.shiftKey) {
                  e.preventDefault();
                  sendMessage();
                }
              }}
              placeholder={
                routeInfo.role === 'STUDENT'
                  ? 'Ask why an answer was wrong or request a study plan...'
                  : 'Ask AI to create exams, generate/import questions, or analyze results...'
              }
            />
            <button type="submit" className="kuizu-ai-send-btn" disabled={loading || !input.trim()}>
              Send
            </button>
          </form>
        </div>
      )}

      <button
        type="button"
        className="kuizu-ai-launcher"
        onClick={() => setIsOpen((o) => !o)}
        aria-label="Toggle Kuizu AI Assistant"
      >
        <span className="kuizu-ai-launcher-icon">{isOpen ? '✕' : '✨'}</span>
        <span className="kuizu-ai-launcher-text">
          {isOpen ? 'Close AI' : routeInfo.role === 'STUDENT' ? 'Study Coach' : 'Kuizu AI'}
        </span>
      </button>
    </div>
  );
};

export default AiChatbotWidget;
