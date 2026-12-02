import { useState } from 'react'
import './App.css'
import Cards from './Cards'
import Payments from './Payments'
import Board from './Board'
import Admin from './Admin'

const API = '/app/api'
const STORAGE_KEY = 'team2_session'

type Session = {
  token: string
  role: string
  username: string
}

function loadSession(): Session | null {
  try {
    const raw = localStorage.getItem(STORAGE_KEY)
    if (!raw) return null
    const s = JSON.parse(raw)
    if (typeof s?.token === 'string' && typeof s?.username === 'string') {
      return { token: s.token, role: s.role ?? '', username: s.username }
    }
  } catch { /* noop */ }
  return null
}

function saveSession(s: Session) {
  try { localStorage.setItem(STORAGE_KEY, JSON.stringify(s)) } catch { /* noop */ }
}

function clearSession() {
  try { localStorage.removeItem(STORAGE_KEY) } catch { /* noop */ }
}

type View = 'cards' | 'payments' | 'board' | 'admin'

export default function App() {
  const [session, setSession] = useState<Session | null>(() => loadSession())
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [loginMsg, setLoginMsg] = useState('')
  const [loading, setLoading] = useState(false)
  const [view, setView] = useState<View>('cards')

  const loggedIn = session !== null
  const isAdmin = session?.role === 'ADMIN'

  async function login() {
    setLoginMsg('')
    if (!username.trim() || !password) {
      setLoginMsg('아이디와 비밀번호를 입력하세요')
      return
    }
    setLoading(true)
    try {
      const res = await fetch(`${API}/login`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ username, password }),
      })
      if (!res.ok) {
        setLoginMsg(`로그인 실패 (HTTP ${res.status})`)
        return
      }
      const data = await res.json()
      const next: Session = { token: data.token, role: data.role ?? '', username }
      setSession(next)
      saveSession(next)
      setPassword('')
      setView('cards')
    } catch (e) {
      setLoginMsg('서버 연결 실패: ' + String(e))
    } finally {
      setLoading(false)
    }
  }

  function logout() {
    setSession(null)
    setUsername('')
    setPassword('')
    setLoginMsg('')
    setView('cards')
    clearSession()
  }

  if (!loggedIn) {
    return (
      <div className="login-page">
        <div className="login-card">
          <div className="login-logo">
            <div className="logo-icon">T2</div>
            <div className="logo-text">Team2 Card</div>
          </div>
          <h1 className="login-title">카드 서비스 로그인</h1>
          <div className="login-form">
            <div className="form-group">
              <label htmlFor="username">아이디</label>
              <input
                id="username"
                value={username}
                onChange={e => setUsername(e.target.value)}
                onKeyDown={e => e.key === 'Enter' && login()}
                placeholder="아이디 입력"
                autoComplete="username"
              />
            </div>
            <div className="form-group">
              <label htmlFor="password">비밀번호</label>
              <input
                id="password"
                type="password"
                value={password}
                onChange={e => setPassword(e.target.value)}
                onKeyDown={e => e.key === 'Enter' && login()}
                placeholder="비밀번호 입력"
                autoComplete="current-password"
              />
            </div>
            <button className="login-btn" onClick={login} disabled={loading}>
              {loading ? '로그인 중...' : '로그인'}
            </button>
            {loginMsg && <p className="login-error">{loginMsg}</p>}
          </div>
          <div className="login-hint">
            <strong>테스트 계정</strong>
            <div><code>kim / kim1234</code> <span className="hint-role">일반 고객</span></div>
            <div><code>lee / lee1234</code> <span className="hint-role">일반 고객</span></div>
            <div><code>admin / admin1234</code> <span className="hint-role">관리자</span></div>
          </div>
        </div>
      </div>
    )
  }

  return (
    <>
      <header className="header">
        <div className="header-inner">
          <div className="header-left">
            <div className="header-logo">
              <span className="logo-mark">T2</span>
              <span className="logo-name">Team2 Card</span>
            </div>
            <nav className="nav">
              <button className={view === 'cards' ? 'nav-item active' : 'nav-item'} onClick={() => setView('cards')}>
                내 카드
              </button>
              <button className={view === 'payments' ? 'nav-item active' : 'nav-item'} onClick={() => setView('payments')}>
                결제내역
              </button>
              <button className={view === 'board' ? 'nav-item active' : 'nav-item'} onClick={() => setView('board')}>
                게시판
              </button>
              {isAdmin && (
                <button className={view === 'admin' ? 'nav-item active' : 'nav-item'} onClick={() => setView('admin')}>
                  관리자
                </button>
              )}
            </nav>
          </div>
          <div className="header-right">
            <span className="user-info">
              {session.username}
              {session.role && <span className="user-role">{session.role}</span>}
            </span>
            <button className="logout-btn" onClick={logout}>로그아웃</button>
          </div>
        </div>
      </header>

      <main className="main">
        {view === 'cards' && <Cards token={session.token} />}
        {view === 'payments' && <Payments token={session.token} />}
        {view === 'board' && <Board token={session.token} />}
        {view === 'admin' && isAdmin && <Admin token={session.token} apiBase={API} />}
      </main>
    </>
  )
}
