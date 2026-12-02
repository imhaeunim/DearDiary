import { useCallback, useEffect, useRef, useState, type FormEvent, type ReactNode } from 'react'
import { NavLink, Route, Routes, useLocation, useNavigate, useParams } from 'react-router-dom'
import './App.css'
import './retro.css'

type Account = { id: string; nickname: string; publicId: string | null }
type Message = { id: string; body: string; senderDisplayName: string; anonymous: boolean; createdAt: string; readAt?: string | null; imageUrl?: string | null; senderPublicId?: string | null }
type Page = { items: Message[]; nextCursor: string | null }
type AlbumEntry = { id: string; body: string; senderDisplayName?: string | null; createdAt: string; imageUrl: string | null; hasImage: boolean; showImage: boolean; showText: boolean }
type AlbumVisibility = { showImage: boolean; showText: boolean }
type AlbumPage = { items: AlbumEntry[]; nextCursor: string | null }
type Block = { blockId: string; mode: 'ANONYMOUS' | 'ALL'; messageId: string | null }
class ApiError extends Error { status: number; constructor(status: number, message: string) { super(message); this.status = status } }

async function api<T>(path: string, options: { method?: string; body?: unknown; key?: string } = {}): Promise<T> {
  const method = options.method ?? 'GET'; const headers: Record<string, string> = {}
  if (options.body !== undefined && !(options.body instanceof FormData)) headers['Content-Type'] = 'application/json'
  if (options.key) headers['Idempotency-Key'] = options.key
  if (!['GET', 'HEAD'].includes(method) && path !== '/api/auth/signup') {
    const response = await fetch('/api/csrf', { credentials: 'same-origin' })
    if (!response.ok) throw new ApiError(response.status, '요청을 준비하지 못했어요. 다시 시도해 주세요.')
    const csrf: { headerName: string; token: string } = await response.json(); headers[csrf.headerName] = csrf.token
  }
  const response = await fetch(path, { method, headers, credentials: 'same-origin', body: options.body === undefined ? undefined : options.body instanceof FormData ? options.body : JSON.stringify(options.body) })
  if (!response.ok) {
    const messages: Record<number, string> = { 400: '입력 내용을 다시 확인해 주세요.', 401: '로그인이 필요하거나 아이디 또는 비밀번호가 올바르지 않아요.', 403: '요청 권한이 없어요. 다시 로그인해 주세요.', 404: '찾을 수 없거나 이용할 수 없는 항목이에요.', 409: '이미 사용 중이거나 이전 요청과 충돌했어요.', 429: '요청이 많거나 한도에 도달했어요. 잠시 후 다시 확인해 주세요. 일반 일기는 하루 30개, 이미지 첨부는 5개까지 가능해요.' }
    throw new ApiError(response.status, messages[response.status] ?? '요청을 처리하지 못했어요. 잠시 후 다시 시도해 주세요.')
  }
  const text = await response.text()
  return text ? JSON.parse(text) as T : undefined as T
}
async function waitForBackend(signal: AbortSignal) {
  const deadline = Date.now() + 120_000
  while (!signal.aborted && Date.now() < deadline) {
    try {
      const response = await fetch('/api/health', { cache: 'no-store', signal: AbortSignal.any([signal, AbortSignal.timeout(15_000)]) })
      if (response.ok) return
    } catch (error) {
      if (signal.aborted) throw error
    }
    await new Promise<void>((resolve, reject) => {
      const timer = window.setTimeout(() => { signal.removeEventListener('abort', onAbort); resolve() }, 3000)
      function onAbort() { window.clearTimeout(timer); reject(new DOMException('Aborted', 'AbortError')) }
      if (signal.aborted) onAbort()
      else signal.addEventListener('abort', onAbort, { once: true })
    })
  }
  throw new Error('서버에 연결하지 못했어요. 잠시 후 다시 시도해 주세요.')
}
function errorMessage(error: unknown) { return error instanceof Error ? error.message : '연결하지 못했어요. 잠시 후 다시 시도해 주세요.' }
function date(value: string) { return new Intl.DateTimeFormat('ko-KR', { year: 'numeric', month: 'short', day: 'numeric' }).format(new Date(value)) }
function Icon({ name, size = 19 }: { name: string; size?: number }) {
  const paths: Record<string, ReactNode> = { home: <><path d="m3 10 9-7 9 7"/><path d="M5 9v11h14V9M9 20v-6h6v6"/></>, inbox: <><path d="M4 4h16l2 11v5H2v-5z"/><path d="M2 15h6l2 3h4l2-3h6"/></>, sent: <><path d="m22 2-7 20-4-9-9-4Z"/><path d="M22 2 11 13"/></>, write: <><path d="M12 20h9"/><path d="M16.5 3.5a2.1 2.1 0 0 1 3 3L8 18l-4 1 1-4Z"/></>, user: <><circle cx="12" cy="8" r="4"/><path d="M4 21a8 8 0 0 1 16 0"/></>, shield: <><path d="M12 22s8-4 8-11V5l-8-3-8 3v6c0 7 8 11 8 11Z"/><path d="m9 12 2 2 4-4"/></>, arrow: <path d="M5 12h14M13 6l6 6-6 6"/> }
  return <svg width={size} height={size} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">{paths[name]}</svg>
}
function Notice({ children }: { children: ReactNode }) { return <div className="notice" role="alert">{children}</div> }
function AlbumPublishDialog({ count, busy, error, onClose, onConfirm }: { count: number; busy: boolean; error: string; onClose: () => void; onConfirm: (visibility: AlbumVisibility) => void }) {
  const dialog = useRef<HTMLDialogElement>(null); const [mode, setMode] = useState('both')
  useEffect(() => { dialog.current?.showModal() }, [])
  return <dialog ref={dialog} className="album-dialog" aria-labelledby="album-dialog-title" onCancel={event => { event.preventDefault(); if (!busy) onClose() }}>
    <form onSubmit={event => { event.preventDefault(); onConfirm({ showImage: mode !== 'text', showText: mode !== 'image' }) }}>
      <h2 id="album-dialog-title">앨범에 공개하기</h2>
      <p>선택한 일기 {count}개는 보낸 사람 이름 없이 공개됩니다. 이미지가 있는 일기의 표시 방식을 선택해 주세요.</p>
      <label className="album-dialog-option"><input type="radio" name="album-mode" checked={mode === 'both'} onChange={() => setMode('both')}/> 이미지와 멘트</label>
      <label className="album-dialog-option"><input type="radio" name="album-mode" checked={mode === 'image'} onChange={() => setMode('image')}/> 이미지만</label>
      <label className="album-dialog-option"><input type="radio" name="album-mode" checked={mode === 'text'} onChange={() => setMode('text')}/> 멘트만</label>
      <p>이미지가 없는 일기는 멘트가 공개돼요.</p>
      {error && <Notice>{error}</Notice>}
      <div className="album-dialog-actions"><button type="button" className="outline" disabled={busy} onClick={onClose}>취소</button><button type="submit" className="primary" disabled={busy}>{busy ? '추가하는 중' : '앨범에 추가'}</button></div>
    </form>
  </dialog>
}
function MemoryPreviewDialog({ entry, onClose }: { entry: AlbumEntry; onClose: () => void }) {
  const dialog = useRef<HTMLDialogElement>(null)
  useEffect(() => { dialog.current?.showModal() }, [])
  return <dialog ref={dialog} className="memory-dialog" aria-label="쪽지 상세보기" onCancel={event => { event.preventDefault(); onClose() }}>
    <div className="memory-dialog-header"><span className="eyebrow">A NOTE FOR YOU</span><button type="button" className="memory-close" onClick={onClose} aria-label="닫기">×</button></div>
    <div className="memory-dialog-content">
      <time className="memory-date" dateTime={entry.createdAt}>{date(entry.createdAt)}</time>
      {entry.imageUrl && <div className="memory-photo"><img src={entry.imageUrl} alt="쪽지 첨부 이미지"/></div>}
      {entry.showText && entry.body && <p className="memory-message">{entry.body}</p>}
      {entry.senderDisplayName && <strong className="memory-sender">FROM. {entry.senderDisplayName}</strong>}
    </div>
  </dialog>
}
function AlbumEditDialog({ entry, position, total, busy, error, orderReady = true, onClose, onSave, onMove, onRemove }: { entry: AlbumEntry; position: number; total: number; orderReady?: boolean; busy: boolean; error: string; onClose: () => void; onSave: (visibility: AlbumVisibility) => void; onMove: (position: number) => void; onRemove: () => void }) {
  const dialog = useRef<HTMLDialogElement>(null)
  const [mode, setMode] = useState(() => entry.showImage ? (entry.showText ? 'both' : 'image') : 'text')
  useEffect(() => { dialog.current?.showModal() }, [])
  return <dialog ref={dialog} className="album-dialog album-edit-dialog" aria-labelledby="album-edit-title" onCancel={event => { event.preventDefault(); if (!busy) onClose() }}>
    <form onSubmit={event => { event.preventDefault(); onSave({ showImage: mode !== 'text', showText: mode !== 'image' }) }}>
      <h2 id="album-edit-title">공개 앨범 편집</h2>
      <p><b>{position}번째 일기</b>{entry.body ? ` · ${entry.body}` : ''}</p>
      {entry.hasImage ? <fieldset className="album-edit-options"><legend>공개할 내용</legend>
        <label className="album-dialog-option"><input type="radio" name="edit-album-mode" checked={mode === 'both'} onChange={() => setMode('both')}/> 이미지와 멘트</label>
        <label className="album-dialog-option"><input type="radio" name="edit-album-mode" checked={mode === 'image'} onChange={() => setMode('image')}/> 이미지만</label>
        <label className="album-dialog-option"><input type="radio" name="edit-album-mode" checked={mode === 'text'} onChange={() => setMode('text')}/> 멘트만</label>
      </fieldset> : <p>이미지가 없는 일기는 멘트가 공개돼요.</p>}
      <p>보낸 사람 이름은 공개되지 않아요.</p>
      {error && <Notice>{error}</Notice>}
      <div className="album-edit-order" aria-label="일기 순서 변경"><button type="button" className="outline" disabled={busy || !orderReady || position <= 1} onClick={() => onMove(position - 1)}>← 앞으로</button><button type="button" className="outline" disabled={busy || !orderReady || position >= total} onClick={() => onMove(position + 1)}>뒤로 →</button><button type="button" className="text-button" disabled={busy} onClick={onRemove}>앨범에서 제거</button></div>
      <div className="album-dialog-actions"><button type="button" className="outline" disabled={busy} onClick={onClose}>{entry.hasImage ? '취소' : '닫기'}</button>{entry.hasImage && <button type="submit" className="primary" disabled={busy}>{busy ? '저장 중…' : '저장'}</button>}</div>
    </form>
  </dialog>
}
function Brand() { return <NavLink className="brand" to="/"><img className="brand-wordmark" src="/images/retro/logo-screen-choice.png" alt="Dear Diary"/></NavLink> }

function safeNextPath(value: string | null) {
  if (!value || !value.startsWith('/') || value.startsWith('//') || value.includes('\\')) return '/'
  try { const url = new URL(value, window.location.origin); return url.origin === window.location.origin ? url.pathname + url.search + url.hash : '/' } catch { return '/' }
}

function Auth({ onLogin }: { onLogin: () => Promise<void> }) {
  const navigate = useNavigate(); const [signup, setSignup] = useState(() => new URLSearchParams(window.location.search).get('signup') === '1'); const [error, setError] = useState(() => new URLSearchParams(window.location.search).get('kakao') === 'error' ? '카카오 로그인을 완료하지 못했어요. 다시 시도해 주세요.' : ''); const [success, setSuccess] = useState(''); const [busy, setBusy] = useState(false); const [publicId, setPublicId] = useState(''); const [suggestionLoading, setSuggestionLoading] = useState(false); const publicIdEdited = useRef(false); const [kakaoEnabled, setKakaoEnabled] = useState(false)
  const [loginId, setLoginId] = useState(''); const [password, setPassword] = useState(''); const [passwordConfirm, setPasswordConfirm] = useState('')
  const [idChecks, setIdChecks] = useState<Record<'loginId' | 'publicId', { value: string; status: 'checking' | 'available' | 'taken' | 'error' } | null>>({ loginId: null, publicId: null })
  const idPattern = /^[A-Za-z0-9][A-Za-z0-9._-]{3,29}$/
  async function checkId(type: 'loginId' | 'publicId', value: string) {
    if (!idPattern.test(value)) return
    const normalized = value.toLowerCase()
    setIdChecks(previous => ({ ...previous, [type]: { value: normalized, status: 'checking' } }))
    try { const result = await api<{ available: boolean }>(`/api/auth/signup/availability?type=${type}&value=${encodeURIComponent(value)}`); setIdChecks(previous => previous[type]?.value === normalized ? { ...previous, [type]: { value: normalized, status: result.available ? 'available' : 'taken' } } : previous) }
    catch { setIdChecks(previous => previous[type]?.value === normalized ? { ...previous, [type]: { value: normalized, status: 'error' } } : previous) }
  }
  function idStatus(type: 'loginId' | 'publicId', value: string) { const check = idChecks[type]; return check?.value === value.toLowerCase() ? check.status : undefined }
  function idMessage(type: 'loginId' | 'publicId', value: string) { const status = idStatus(type, value); return status === 'checking' ? '확인 중이에요.' : status === 'available' ? '사용할 수 있는 아이디예요.' : status === 'taken' ? '이미 사용 중인 아이디예요.' : status === 'error' ? '확인하지 못했어요. 다시 시도해 주세요.' : '영문 또는 숫자로 시작하고 영문, 숫자, ., _, -를 사용해 4~30자로 입력해 주세요.' }
  useEffect(() => { if (!signup || publicIdEdited.current) return; let cancelled = false; setSuggestionLoading(true); api<{ publicId: string }>('/api/auth/signup/suggestion').then(result => { if (!cancelled && !publicIdEdited.current) setPublicId(result.publicId) }).catch(() => {}).finally(() => { if (!cancelled) setSuggestionLoading(false) }); return () => { cancelled = true } }, [signup])
  useEffect(() => { api<{ kakao: boolean }>('/api/auth/providers').then(result => setKakaoEnabled(result.kakao)).catch(() => setKakaoEnabled(false)) }, [])
  function startKakao() {
    try { window.sessionStorage.setItem('deardiary.kakao.next', safeNextPath(new URLSearchParams(window.location.search).get('next'))) } catch { /* Login can still continue without a saved destination. */ }
    window.location.assign('/oauth2/authorization/kakao')
  }
  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault(); setError(''); setSuccess(''); setBusy(true)
    const form = new FormData(event.currentTarget); if (signup && (idStatus('loginId', loginId) !== 'available' || idStatus('publicId', publicId) !== 'available' || password !== passwordConfirm)) { setError('아이디 중복 확인과 비밀번호 일치를 확인해 주세요.'); setBusy(false); return }
    try { if (signup) { await api('/api/auth/signup', { method: 'POST', body: { loginId, password, nickname: form.get('nickname'), publicId } }); setSignup(false); setSuccess('가입이 완료되었어요. 로그인해 주세요.') } else { await api('/api/auth/login', { method: 'POST', body: { loginId, password } }); await onLogin(); const next = new URLSearchParams(window.location.search).get('next'); if (next) navigate(safeNextPath(next)) } } catch (err) { setError(signup && err instanceof ApiError && err.status === 409 ? '로그인 아이디 또는 공개 아이디가 이미 사용 중이에요. 확인 후 다시 시도해 주세요.' : errorMessage(err)) } finally { setBusy(false) }
  }
  return <div className={`auth-page ${signup ? "is-signup" : "is-login"}`}><header className="auth-header"><Brand/><span>당신의 마음을 담아</span></header><div className="auth-layout"><div className="auth-story"><div className="small-label"><span/> A LETTER FOR YOU</div><h1>우리의 순간으로<br/><em>다이어리를 채워줘.</em></h1><p>친구와 함께한 추억, 아직 못 다 한 말.<br/>소중한 마음을 한 페이지씩 모아보세요.</p><span className="story-foot">SOME WORDS ARE WORTH KEEPING.</span></div><section className="auth-card"><div className="card-top"><span className="eyebrow">WELCOME TO DEAR DIARY</span><h2>{signup ? '처음 만나는 우리' : '다시 만나 반가워요'}</h2><p>{signup ? '마음을 나눌 준비를 시작해요.' : '로그인하고 도착한 마음을 확인해 보세요.'}</p></div><form onSubmit={submit} className="form-stack" key={signup ? 'signup' : 'login'}><label>아이디<div className="signup-id-row"><input name="loginId" value={loginId} onChange={event => { setLoginId(event.target.value); setIdChecks(previous => ({ ...previous, loginId: null })) }} required minLength={4} maxLength={30} pattern="[A-Za-z0-9][A-Za-z0-9._\-]{3,29}" title="영문 또는 숫자로 시작하고 영문, 숫자, ., _, -를 사용해 주세요" placeholder="아이디를 입력해 주세요" autoComplete="username"/>{signup && <button type="button" className="outline" disabled={!idPattern.test(loginId) || idStatus('loginId', loginId) === 'checking'} onClick={() => void checkId('loginId', loginId)}>중복 확인</button>}</div></label>{signup && <p className="hint" role="status">{idMessage('loginId', loginId)}</p>}<label>비밀번호<input name="password" value={password} onChange={event => setPassword(event.target.value)} required minLength={8} maxLength={64} type="password" placeholder="비밀번호를 입력해 주세요" autoComplete={signup ? 'new-password' : 'current-password'}/></label>{signup && <><label>비밀번호 확인<input name="passwordConfirm" type="password" value={passwordConfirm} onChange={event => setPasswordConfirm(event.target.value)} required minLength={8} maxLength={64} autoComplete="new-password" placeholder="비밀번호를 다시 입력해 주세요"/></label>{passwordConfirm && <p className="hint" role="status">{password === passwordConfirm ? '비밀번호가 일치해요.' : '비밀번호가 일치하지 않아요.'}</p>}<label>닉네임<input name="nickname" required maxLength={30} placeholder="사용할 닉네임을 입력해 주세요"/></label><label>공개 아이디<div className="signup-id-row"><div className="public-id-input"><span aria-hidden="true">@</span><input name="publicId" aria-label="공개 아이디" value={publicId} onChange={event => { publicIdEdited.current = true; setPublicId(event.target.value); setIdChecks(previous => ({ ...previous, publicId: null })) }} required minLength={4} maxLength={30} pattern="[A-Za-z0-9][A-Za-z0-9._\-]{3,29}" title="영문 또는 숫자로 시작하고 영문, 숫자, ., _, -를 사용해 주세요" placeholder={suggestionLoading ? '아이디를 추천하는 중…' : '나만의 공개 아이디'} autoComplete="off"/></div><button type="button" className="outline" disabled={!idPattern.test(publicId) || idStatus('publicId', publicId) === 'checking'} onClick={() => void checkId('publicId', publicId)}>중복 확인</button></div></label><p className="hint" role="status">{idMessage('publicId', publicId)}</p></>}{error && <Notice>{error}</Notice>}{success && <p className="success">{success}</p>}<button className="primary full" disabled={busy || (signup && (idStatus('loginId', loginId) !== 'available' || idStatus('publicId', publicId) !== 'available' || !passwordConfirm || password !== passwordConfirm))}>{busy ? '잠시만 기다려 주세요' : signup ? '가입하기' : '로그인'} <Icon name="arrow" size={16}/></button></form><div className="social-login"><div className="social-login-divider"><span>또는</span></div><button type="button" className="kakao-login" onClick={startKakao} disabled={!kakaoEnabled}><span className="kakao-mark" aria-hidden="true"/>카카오로 시작하기</button>{!kakaoEnabled && <p className="hint">카카오 로그인을 준비하고 있어요.</p>}</div><div className="auth-switch">{signup ? '이미 계정이 있나요?' : '아직 계정이 없나요?'} <button className="text-button" onClick={() => { setSignup(!signup); setError(''); setSuccess('') }}>{signup ? '로그인' : '회원가입'}</button></div></section></div><footer className="auth-footer">© DEAR DIARY <span>소중한 마음이 머무는 곳</span></footer></div>
}

function Shell({ account, children, onLogout }: { account: Account; children: ReactNode; onLogout: () => Promise<void> }) {
  const [loggingOut, setLoggingOut] = useState(false); const [logoutError, setLogoutError] = useState('')
  async function logout() { setLoggingOut(true); setLogoutError(''); try { await onLogout() } catch (err) { setLogoutError(errorMessage(err)) } finally { setLoggingOut(false) } }
  const links = [{ to: '/', icon: 'home', text: '홈' }, { to: '/inbox', icon: 'inbox', text: '받은 일기' }, { to: '/outbox', icon: 'sent', text: '보낸 일기' }, { to: '/write', icon: 'write', text: '일기 보내기' }, { to: '/profile', icon: 'user', text: '내 프로필' }]
  return <div className="workspace"><aside className="sidebar"><Brand/><div className="side-heading">MY SPACE</div><nav className="side-nav">{links.map(link => <NavLink key={link.to} to={link.to} end={link.to === '/'}><Icon name={link.icon}/><span>{link.text}</span></NavLink>)}</nav><div className="side-note"><p>오늘도 당신의 마음이<br/><b>다정하게 닿기를.</b></p></div><div className="side-user"><div className="avatar">{Array.from(account.nickname)[0]}</div><div><strong>{account.nickname}</strong><small>나의 공간</small></div></div></aside><div className="main-shell"><header className="topbar"><span>당신의 하루에 마음 한 조각</span><div><span className="top-dot"/> {account.nickname}님의 다이어리 <button type="button" className="outline logout-button" disabled={loggingOut} onClick={() => void logout()}>{loggingOut ? '로그아웃 중…' : '로그아웃'}</button></div></header>{logoutError && <div className="logout-error" role="alert">{logoutError}</div>}<main className="main-content">{children}</main><footer className="main-footer">© DEAR DIARY <span>마음이 머무는 작은 공간</span></footer></div><nav className="mobile-nav">{links.map(link => <NavLink key={link.to} to={link.to} end={link.to === '/'}><Icon name={link.icon} size={20}/><span>{link.text}</span></NavLink>)}</nav></div>
}
function PageHeader({ eyebrow, title, subtitle, action }: { eyebrow: string; title: string; subtitle: string; action?: ReactNode }) { return <div className="page-heading"><div><div className="eyebrow">{eyebrow}</div><h1>{title}<span className="heading-dot">.</span></h1><p>{subtitle}</p></div>{action}</div> }
function Empty({ title, description }: { title: string; description: string }) { return <div className="empty"><strong>{title}</strong><p>{description}</p></div> }

function SentConfirmation({ account, returnTo }: { account: Account | null; returnTo?: string }) {
  const [copyState, setCopyState] = useState<'idle' | 'copied' | 'error'>('idle')
  useEffect(() => { window.scrollTo({ top: 0, behavior: 'instant' }) }, [])
  const profileUrl = account?.publicId ? `${window.location.origin}/p/${encodeURIComponent(account.publicId)}` : ''
  async function copyProfile() {
    try { await navigator.clipboard.writeText(profileUrl); setCopyState('copied') } catch { setCopyState('error') }
  }
  return <section className="sent-confirmation" aria-labelledby="sent-title">
    <div className="sent-confirmation-card" role="status">
      <span className="sent-confirmation-label">A LITTLE NOTE FOR YOU</span>
      
      <h1 id="sent-title">마음이 잘 전달됐어요!</h1>
      <p>소중한 이야기가 다이어리에 도착했어요.</p>
      <div className="sent-confirmation-divider"/>
      <h2>나도 프로필 공유해서<br/>일기 받기!</h2>
      <p>친구들과 연인에게 내 다이어리를 공유하고<br/>우리의 추억을 한 페이지씩 모아보세요.</p>
      {!account ? <NavLink className="primary sent-confirmation-primary" to="/?signup=1">회원가입하고 내 다이어리 만들기 <Icon name="arrow" size={16}/></NavLink> : profileUrl ? <><button className="primary sent-confirmation-primary" onClick={() => void copyProfile()}>{copyState === 'copied' ? '프로필 링크 복사 완료' : '내 프로필 링크 복사하기'} <Icon name="arrow" size={16}/></button>{copyState === 'error' && <p className="sent-copy-error">복사하지 못했어요. 아래 링크를 직접 복사해 주세요.</p>}<p className="sent-profile-url">{profileUrl}</p></> : <NavLink className="primary sent-confirmation-primary" to="/profile">공개 아이디 만들기 <Icon name="arrow" size={16}/></NavLink>}
      {returnTo ? <NavLink className="sent-confirmation-back" to={returnTo}>← 다이어리로 돌아가기</NavLink> : <NavLink className="sent-confirmation-back" to="/outbox">보낸 일기 보러 가기 →</NavLink>}
    </div>
  </section>
}

function MessageList({ type }: { type: 'inbox' | 'sent' }) {
  const [page, setPage] = useState<Page | null>(null); const [error, setError] = useState(''); const [loading, setLoading] = useState(true); const [moreLoading, setMoreLoading] = useState(false)
  const load = useCallback(async (cursor?: string) => { setMoreLoading(true); try { const data = await api<Page>(`/api/messages/${type}${cursor ? `?cursor=${encodeURIComponent(cursor)}` : ''}`); setError(''); setPage(old => cursor && old ? { ...data, items: [...old.items, ...data.items] } : data) } catch (err) { setError(errorMessage(err)) } finally { setLoading(false); setMoreLoading(false) } }, [type])
  useEffect(() => { api<Page>(`/api/messages/${type}`).then(setPage).catch(err => setError(errorMessage(err))).finally(() => setLoading(false)) }, [type])
  const inbox = type === 'inbox'
  const [selected, setSelected] = useState<string[]>([]); const [publishing, setPublishing] = useState(false); const [dialogOpen, setDialogOpen] = useState(false); const [dialogError, setDialogError] = useState(''); const [success, setSuccess] = useState('')
  async function publishSelected(visibility: AlbumVisibility) { if (!selected.length) return; setPublishing(true); setDialogError(''); setSuccess(''); let done = 0; try { for (const id of selected) { await api(`/api/messages/${id}/album`, { method: 'PUT', body: visibility }); done++; setSelected(old => old.filter(value => value !== id)) } setDialogOpen(false); setSuccess(`${done}개 일기를 앨범에 추가했어요.`) } catch (err) { setDialogError(`${done}개를 추가했어요. 남은 일기는 다시 시도해 주세요. ${errorMessage(err)}`) } finally { setPublishing(false) } }
  async function remove(id: string) { if (!window.confirm('내 일기함에서 이 일기를 삭제할까요?')) return; try { await api(`/api/messages/${id}`, { method: 'DELETE' }); setPage(old => old && { ...old, items: old.items.filter(item => item.id !== id) }) } catch (err) { setError(errorMessage(err)) } }
  return <div className="message-list-screen"><PageHeader eyebrow={inbox ? 'LETTERS TO YOU' : 'LETTERS FROM YOU'} title={inbox ? '받은 일기' : '보낸 일기'} subtitle={inbox ? '당신에게 도착한 마음을 확인해 보세요.' : '당신이 전한 마음을 모아두었어요.'} action={<NavLink className="outline" to="/write"><Icon name="write" size={17}/> 일기 보내기</NavLink>}/><div className="list-toolbar"><span>불러온 일기 <b>{page?.items.length ?? 0}</b></span><span>최신순</span></div>{inbox && <div className="album-select"><button className="outline" disabled={!selected.length || publishing} onClick={() => { setDialogError(''); setDialogOpen(true) }}>선택한 일기 앨범에 추가 ({selected.length})</button><NavLink className="text-button" to="/album">앨범 순서 관리</NavLink></div>}{success && <p className="success" role="status">{success}</p>}{error && <Notice>{error}</Notice>}{dialogOpen && <AlbumPublishDialog count={selected.length} busy={publishing} error={dialogError} onClose={() => setDialogOpen(false)} onConfirm={show => void publishSelected(show)}/>}{loading ? <div className="empty">일기를 불러오는 중이에요.</div> : !page?.items.length ? <Empty title={inbox ? '아직 받은 일기가 없어요' : '아직 보낸 일기가 없어요'} description={inbox ? '도착한 마음은 이곳에서 확인할 수 있어요.' : '누군가에게 먼저 마음을 전해 보세요.'}/> : <div className="message-list">{page.items.map(item => <article key={item.id} className="message-row">{inbox && <input type="checkbox" aria-label={`${item.senderDisplayName} 일기 선택`} checked={selected.includes(item.id)} onChange={e => setSelected(old => e.target.checked ? [...old, item.id] : old.filter(id => id !== item.id))}/>}{(item.imageUrl || (inbox && !item.readAt)) && <div className="message-thumbnail">{item.imageUrl && <img src={item.imageUrl} alt="첨부 이미지"/>}{inbox && !item.readAt && <i aria-label="읽지 않음"/>}</div>}<div className="message-content">{inbox ? <NavLink to={`/inbox/${item.id}`}><div className="row-label">{item.senderDisplayName} {item.anonymous && <span className="pill">익명</span>}</div><p>{item.body}</p></NavLink> : <><div className="row-label">{item.anonymous ? `익명 · ${item.senderDisplayName}` : '닉네임으로 보냄'}</div><p>{item.body}</p></>}</div><div className="row-end"><time>{date(item.createdAt)}</time><button onClick={() => void remove(item.id)} className="subtle-button" aria-label="일기 삭제">삭제</button></div></article>)}</div>}{page?.nextCursor ? <button className="outline load-more" disabled={moreLoading} onClick={() => void load(page.nextCursor!)}>{moreLoading ? '불러오는 중…' : '이전 일기 더 보기'}</button> : page && page.items.length > 0 && <p className="list-end">불러온 일기 {page.items.length}개 · 마지막 일기까지 확인했어요.</p>}{!inbox && <p className="page-footnote">보낸 일기에는 상대방 정보가 표시되지 않아요.</p>}</div>
}

function useImagePreview() {
  const [image, setImageValue] = useState<File | null>(null)
  const [preview, setPreview] = useState('')
  const previewRef = useRef('')
  useEffect(() => () => { if (previewRef.current) URL.revokeObjectURL(previewRef.current) }, [])
  function setImage(file: File | null) {
    if (previewRef.current) URL.revokeObjectURL(previewRef.current)
    const url = file ? URL.createObjectURL(file) : ''
    previewRef.current = url
    setImageValue(file)
    setPreview(url)
  }
  return { image, preview, setImage }
}

function Compose({ account }: { account: Account }) {
  const [today] = useState(() => date(new Date().toISOString()))
  const navigate = useNavigate(); const [anonymous, setAnonymous] = useState(false); const [body, setBody] = useState(''); const [name, setName] = useState(''); const [recipient, setRecipient] = useState(new URLSearchParams(window.location.search).get('to') ?? ''); const fixedRecipient = new URLSearchParams(window.location.search).has('to'); const [recipientLookup, setRecipientLookup] = useState<{ id: string; status: 'checking' | 'valid' | 'unavailable' | 'closed' | 'self' | 'error'; name?: string } | null>(null); const [lookupRequest, setLookupRequest] = useState<{ id: string; attempt: number } | null>(() => { const id = recipient.trim().replace(/^@+/, '').toLowerCase(); return fixedRecipient && id ? { id, attempt: 0 } : null }); const { image, preview, setImage } = useImagePreview(); const imageInput = useRef<HTMLInputElement>(null); const [error, setError] = useState(''); const [busy, setBusy] = useState(false); const request = useRef({ payload: '', key: '' })
  const recipientId = recipient.trim().replace(/^@+/, '').toLowerCase()
  const lookup = lookupRequest?.id === recipientId && account.publicId?.toLowerCase() === recipientId ? { id: recipientId, status: 'self' as const } : recipientLookup?.id === recipientId ? recipientLookup : lookupRequest?.id === recipientId ? { id: recipientId, status: 'checking' as const } : null
  const validRecipient = lookup?.status === 'valid'
  const recipientName = validRecipient ? lookup.name ?? '받는 사람' : '받는 사람'
  useEffect(() => {
    if (!lookupRequest || lookupRequest.id !== recipientId || !/^[a-z0-9][a-z0-9._-]{3,29}$/.test(recipientId)) return
    let cancelled = false
    if (account.publicId?.toLowerCase() === recipientId) return
    api<{ nickname: string; acceptsMessages: boolean }>(`/api/profiles/${encodeURIComponent(recipientId)}`)
      .then(profile => { if (!cancelled) setRecipientLookup({ id: recipientId, status: profile.acceptsMessages ? 'valid' : 'closed', name: profile.nickname }) })
      .catch(err => { if (!cancelled) setRecipientLookup({ id: recipientId, status: err instanceof ApiError && err.status === 404 ? 'unavailable' : 'error' }) })
    return () => { cancelled = true }
  }, [lookupRequest, recipientId, account.publicId])
  function checkRecipient() { setRecipientLookup(null); setLookupRequest(previous => ({ id: recipientId, attempt: (previous?.attempt ?? 0) + 1 })) }
  async function submit(event: FormEvent) { event.preventDefault(); setError(''); if (!validRecipient) { setError('받는 사람의 공개 아이디를 먼저 확인해 주세요.'); return } if (anonymous && !name.trim()) { setError('익명으로 보낼 때도 닉네임이나 이름을 꼭 적어주세요.'); return } if (image && image.size > 5 * 1024 * 1024) { setError('이미지는 5MB 이하여야 해요.'); return }; setBusy(true); try { const payload = { body, anonymous, ...(anonymous ? { senderName: name.trim() } : {}), recipientPublicId: recipientId }; const serialized = JSON.stringify(payload) + (image ? `${image.name}:${image.size}:${image.lastModified}` : ''); if (request.current.payload !== serialized) request.current = { payload: serialized, key: crypto.randomUUID() }; const form = new FormData(); if (image) { Object.entries(payload).forEach(([k, v]) => form.append(k, String(v))); form.append('image', image) }; await api('/api/messages', { method: 'POST', body: image ? form : payload, key: request.current.key }); setBody(''); setName(''); setImage(null); if (imageInput.current) imageInput.current.value = ''; request.current = { payload: '', key: '' }; navigate('/sent') } catch (err) { setError(errorMessage(err)) } finally { setBusy(false) } }
  return <form className="live-compose" onSubmit={submit}><div className="recipient-lock">{fixedRecipient ? <><span className="recipient-label">받는 사람</span><div className="recipient-identity"><strong>{lookup?.name ?? (lookup?.status === 'self' ? account.nickname : lookup && lookup.status !== 'checking' ? '받는 사람을 확인할 수 없어요' : '받는 사람 확인 중…')}</strong><span>@{recipientId}</span></div><small>공유 링크로 지정된 받는 사람은 변경할 수 없어요.</small></> : <><label className="recipient-label" htmlFor="recipient-id">받는 사람 공개 아이디</label><div className="recipient-check-row"><div className="recipient-input"><span aria-hidden="true">@</span><input id="recipient-id" value={recipient} onChange={e => { const next = e.target.value.replace(/^@+/, ''); if (next.trim().toLowerCase() !== recipientId) { setRecipientLookup(null); setLookupRequest(null) }; setRecipient(next) }} required maxLength={30} autoComplete="off" placeholder="공개 아이디를 입력해 주세요" aria-describedby="recipient-status"/></div><button type="button" className="outline recipient-check" onClick={checkRecipient} disabled={!/^[a-z0-9][a-z0-9._-]{3,29}$/.test(recipientId) || lookup?.status === 'checking'}>{lookup?.status === 'checking' ? '확인 중…' : '확인'}</button></div></>}<p id="recipient-status" className={`recipient-status ${lookup?.status === 'valid' ? 'is-valid' : lookup && ['unavailable', 'closed', 'self', 'error'].includes(lookup.status) ? 'is-error' : ''}`} role="status" aria-live="polite">{!recipientId ? '공개 아이디를 입력하고 확인 버튼을 눌러주세요.' : !/^[a-z0-9][a-z0-9._-]{3,29}$/.test(recipientId) ? '공개 아이디를 확인해 주세요.' : !lookup ? (fixedRecipient ? '받는 사람을 확인하고 있어요…' : '확인 버튼을 눌러 받는 사람을 확인해 주세요.') : lookup.status === 'checking' ? '받는 사람을 확인하고 있어요…' : lookup.status === 'valid' ? (fixedRecipient ? '' : `✓ ${lookup.name}님에게 보내요`) : lookup.status === 'unavailable' ? '해당 공개 아이디를 찾을 수 없어요.' : lookup.status === 'closed' ? `${lookup.name}님은 현재 일기를 받지 않아요.` : lookup.status === 'self' ? '자신에게는 일기를 보낼 수 없어요.' : '확인하지 못했어요. 다시 시도해 주세요.'}</p>{fixedRecipient && lookup?.status === 'error' && <button type="button" className="text-button recipient-retry" onClick={checkRecipient}>다시 확인</button>}</div><div className="diary-editor"><div className="diary-date">{today}</div><div className="diary-dear">Dear, <strong>{recipientName}</strong></div><label className={`diary-image-input ${preview ? 'has-image' : ''}`}>{preview ? <img src={preview} alt="첨부 이미지 미리보기"/> : <span>＋ 사진을 추가해 주세요</span>}<input ref={imageInput} type="file" accept="image/jpeg,image/png" onChange={e => setImage(e.target.files?.[0] ?? null)}/></label>{image && <button type="button" className="text-button image-remove" onClick={() => { setImage(null); document.querySelectorAll<HTMLInputElement>('.diary-image-input input').forEach(input => { input.value = '' }) }}>사진 삭제</button>}<textarea className="diary-body-input" value={body} onChange={e => setBody(e.target.value)} required maxLength={1000} placeholder="전하고 싶은 마음을 적어주세요."/><div className="diary-from"><div className="from-choice"><label><input type="checkbox" checked={anonymous} onChange={e => setAnonymous(e.target.checked)}/> 익명으로 보내기</label></div><span>From.</span>{anonymous ? <input value={name} required maxLength={30} onChange={e => setName(e.target.value)} placeholder="보내는 이름을 꼭 입력해 주세요"/> : <strong>{account.nickname}</strong>}</div></div>{error && <Notice>{error}</Notice>}<div className="compose-actions"><span>작성한 내용은 받는 사람에게 이 모습 그대로 보여요.</span><button className="primary" disabled={busy || !validRecipient || !body.trim() || (anonymous && !name.trim())}>{busy ? '보내는 중' : '일기 보내기'} <Icon name="arrow" size={16}/></button></div></form>
}
function Write({ account }: { account: Account }) { return <div className="write-screen"><PageHeader eyebrow="WRITE A LETTER" title="일기 보내기" subtitle="받는 사람이 볼 다이어리를 직접 채워주세요."/><Compose account={account}/></div> }
function Detail() {
  const { id } = useParams(); const navigate = useNavigate(); const [message, setMessage] = useState<Message | null>(null); const [error, setError] = useState(''); const [block, setBlock] = useState(false); const [dialogOpen, setDialogOpen] = useState(false); const [dialogError, setDialogError] = useState(''); const [publishing, setPublishing] = useState(false); const [success, setSuccess] = useState('')
  useEffect(() => { if (!id) return; api<Message>(`/api/messages/${id}/read`, { method: 'PATCH' }).then(setMessage).catch(err => setError(errorMessage(err))) }, [id])
  async function setBlockMode(mode: 'ANONYMOUS' | 'ALL') { if (!id) return; try { await api(`/api/messages/${id}/block`, { method: 'PUT', body: { mode } }); setBlock(false); setSuccess('차단 설정을 저장했어요.') } catch (err) { setError(errorMessage(err)) } }
  async function remove() { if (!id || !window.confirm('내 일기함에서 이 일기를 삭제할까요?')) return; try { await api(`/api/messages/${id}`, { method: 'DELETE' }); navigate('/inbox') } catch (err) { setError(errorMessage(err)) } }
  async function publish(visibility: AlbumVisibility) { if (!id) return; setPublishing(true); setDialogError(''); setSuccess(''); try { await api(`/api/messages/${id}/album`, { method: 'PUT', body: visibility }); setDialogOpen(false); setSuccess('앨범에 추가했어요.') } catch (err) { setDialogError(errorMessage(err)) } finally { setPublishing(false) } }
  async function unpublish() { if (!id) return; try { await api(`/api/messages/${id}/album`, { method: 'DELETE' }); setSuccess('앨범에서 제거했어요.') } catch (err) { setError(errorMessage(err)) } }
  return <><button className="back-link" onClick={() => navigate('/inbox')}>← 받은 일기함으로</button>{error && <Notice>{error}</Notice>}{success && <p className="success" role="status">{success}</p>}{dialogOpen && <AlbumPublishDialog count={1} busy={publishing} error={dialogError} onClose={() => setDialogOpen(false)} onConfirm={show => void publish(show)}/>}{message && <><div className="letter-detail"><div className="detail-top"><span className="eyebrow">A LETTER FOR YOU</span><time>{date(message.createdAt)}</time></div><div className="detail-from"><span className="avatar">{message.senderDisplayName.slice(0, 1)}</span><div><small>보낸 사람</small><strong>{message.senderDisplayName} {message.anonymous && <span className="pill">익명</span>}</strong></div></div>{!message.anonymous && message.senderPublicId && <NavLink className="outline sender-diary-link" to={`/p/${encodeURIComponent(message.senderPublicId)}`}>{message.senderDisplayName}님의 다이어리 보기 <Icon name="arrow" size={16}/></NavLink>}<div className="detail-body">{message.body}{message.imageUrl && <img src={message.imageUrl} alt="일기 첨부 이미지" style={{display:"block",maxWidth:"100%",marginTop:20}}/>}</div><div className="detail-actions"><button className="text-button" onClick={() => { setDialogError(''); setDialogOpen(true) }}>앨범에 공개</button><button className="text-button" onClick={() => void unpublish()}>앨범에서 제거</button><button className="text-button" onClick={() => setBlock(!block)}>차단하기</button><button className="text-button" onClick={() => void remove()}>삭제하기</button></div>{block && <div className="block-panel"><p>어떤 일기를 차단할까요?</p><button className="outline" onClick={() => void setBlockMode('ANONYMOUS')}>익명만 차단</button><button className="outline" onClick={() => void setBlockMode('ALL')}>모두 차단</button><small>모두 차단하면 익명과 닉네임 일기가 모두 차단돼요.</small></div>}</div></>}</>
}
type AccountSettings = { loginId: string | null; nickname: string; publicId: string | null; acceptsMessages: boolean }
function Profile({ account, onRefresh }: { account: Account; onRefresh: () => Promise<void> }) {
  const [settings, setSettings] = useState<AccountSettings | null>(null); const [nickname, setNickname] = useState(''); const [acceptsMessages, setAcceptsMessages] = useState(true)
  const [publicId, setPublicId] = useState(account.publicId ?? ''); const [currentPassword, setCurrentPassword] = useState(''); const [newPassword, setNewPassword] = useState(''); const [confirmPassword, setConfirmPassword] = useState(''); const [error, setError] = useState(''); const [success, setSuccess] = useState(''); const [busy, setBusy] = useState(false)
  useEffect(() => { api<AccountSettings>('/api/me/settings').then(info => { setSettings(info); setNickname(info.nickname); setAcceptsMessages(info.acceptsMessages) }).catch(err => setError(errorMessage(err))) }, [])
  async function saveSettings(event: FormEvent) { event.preventDefault(); setError(''); setSuccess(''); setBusy(true); try { const updated = await api<AccountSettings>('/api/me/settings', { method: 'PUT', body: { nickname: nickname.trim(), acceptsMessages } }); setSettings(updated); setNickname(updated.nickname); setAcceptsMessages(updated.acceptsMessages); await onRefresh(); setSuccess('내 정보를 저장했어요.') } catch (err) { setError(errorMessage(err)) } finally { setBusy(false) } }
  async function savePublicId(event: FormEvent) { event.preventDefault(); setError(''); setSuccess(''); setBusy(true); try { await api('/api/me/public-id', { method: 'PUT', body: { publicId } }); await onRefresh(); const updated = await api<AccountSettings>('/api/me/settings'); setSettings(updated); setPublicId(updated.publicId ?? ''); setSuccess('공개 아이디를 저장했어요.') } catch (err) { setError(errorMessage(err)) } finally { setBusy(false) } }
  async function savePassword(event: FormEvent) { event.preventDefault(); setError(''); setSuccess(''); if (newPassword !== confirmPassword) { setError('새 비밀번호가 서로 일치하지 않아요.'); return } if (new TextEncoder().encode(newPassword).length > 72) { setError('새 비밀번호는 UTF-8 기준 72바이트 이하여야 해요.'); return } setBusy(true); try { await api('/api/me/password', { method: 'PUT', body: { currentPassword, newPassword } }); setCurrentPassword(''); setNewPassword(''); setConfirmPassword(''); setSuccess('비밀번호를 변경했어요.') } catch (err) { setError(err instanceof ApiError && err.status === 400 ? '현재 비밀번호와 새 비밀번호를 확인해 주세요. 새 비밀번호는 기존 비밀번호와 달라야 해요.' : errorMessage(err)) } finally { setBusy(false) } }
  return <><PageHeader eyebrow="MY LITTLE SPACE" title="내 프로필" subtitle="내 정보와 마음을 받을 주소를 관리해요."/><div className="profile-card"><div className="profile-banner"><div className="profile-avatar">{Array.from(account.nickname)[0]}</div></div><div className="profile-content"><h2>{account.nickname}</h2><p>{account.publicId ? `@${account.publicId}` : '아직 공개 아이디를 설정하지 않았어요.'}</p>{account.publicId && <><NavLink className="text-button" to={`/p/${encodeURIComponent(account.publicId)}`}>내 공개 앨범 보기　</NavLink><NavLink className="text-button" to="/album">앨범 관리　</NavLink><button className="text-button" onClick={() => void navigator.clipboard.writeText(`${window.location.origin}/p/${encodeURIComponent(account.publicId!)}`).then(() => setSuccess('프로필 링크를 복사했어요.')).catch(() => setError('복사하지 못했어요. 아이디를 직접 선택해 복사해 주세요.'))}>프로필 링크 복사</button></>}<hr/>{error && <Notice>{error}</Notice>}{success && <p className="success" role="status">{success}</p>}{settings ? <><form onSubmit={saveSettings} className="form-stack"><h3>내 정보</h3><div className="account-id"><span>로그인 아이디</span><strong>{settings.loginId ?? '소셜 계정'}</strong><small>로그인 아이디는 변경할 수 없어요.</small></div><label>닉네임<input value={nickname} onChange={e => setNickname(e.target.value)} required maxLength={30}/></label><label className="settings-checkbox"><input type="checkbox" checked={acceptsMessages} onChange={e => setAcceptsMessages(e.target.checked)}/> 일기 받기</label><p className="hint">일기 받기를 끄면 다른 사용자가 새 일기를 보낼 수 없어요.</p><button className="primary" disabled={busy || !nickname.trim()}>내 정보 저장</button></form><hr/>{settings.loginId && <><form onSubmit={savePassword} className="form-stack"><h3>비밀번호 변경</h3><label>현재 비밀번호<input type="password" autoComplete="current-password" value={currentPassword} onChange={e => setCurrentPassword(e.target.value)} required maxLength={64}/></label><label>새 비밀번호<input type="password" autoComplete="new-password" value={newPassword} onChange={e => setNewPassword(e.target.value)} required minLength={8} maxLength={64}/></label><label>새 비밀번호 확인<input type="password" autoComplete="new-password" value={confirmPassword} onChange={e => setConfirmPassword(e.target.value)} required minLength={8} maxLength={64}/></label><p className="hint">8~64자, UTF-8 기준 72바이트 이하로 입력해 주세요.</p><button className="primary" disabled={busy}>비밀번호 변경</button></form><hr/></>}<form onSubmit={savePublicId} className="form-stack"><h3>공유 프로필</h3><label>공개 아이디<div className="public-id-input"><span aria-hidden="true">@</span><input aria-label="공개 아이디" value={publicId} onChange={e => setPublicId(e.target.value)} required minLength={4} maxLength={30} pattern="[A-Za-z0-9][A-Za-z0-9._\-]{3,29}" title="영문 또는 숫자로 시작하고 영문, 숫자, ., _, -를 사용해 주세요" placeholder="나만의 공개 아이디"/></div></label><p className="hint">영문 또는 숫자로 시작하고 영문, 숫자, ., _, -를 사용해 4~30자로 설정해요. @는 사용할 수 없어요. 아이디를 변경하면 이전 아이디는 다른 사람이 사용할 수 있어요.</p><button className="primary" disabled={busy}>공개 아이디 저장 <Icon name="arrow" size={16}/></button></form></> : <p>내 정보를 불러오는 중이에요.</p>}</div></div><section className="profile-block-settings"><Blocks/></section></>
}

function Blocks() {
  const [blocks, setBlocks] = useState<Block[]>([]); const [error, setError] = useState(''); const [loading, setLoading] = useState(true)
  useEffect(() => { api<Block[]>('/api/blocks').then(setBlocks).catch(err => setError(errorMessage(err))).finally(() => setLoading(false)) }, [])
  async function remove(id: string) { if (!window.confirm('이 차단을 해제할까요?')) return; try { await api(`/api/blocks/${id}`, { method: 'DELETE' }); setBlocks(old => old.filter(item => item.blockId !== id)) } catch (err) { setError(errorMessage(err)) } }
  return <><PageHeader eyebrow="YOUR COMFORT MATTERS" title="차단 관리" subtitle="나를 위한 편안한 공간을 만들어 보세요."/>{error && <Notice>{error}</Notice>}{loading ? <div className="empty">불러오는 중이에요.</div> : !blocks.length ? <Empty title="차단한 일기가 없어요" description="받은 일기의 상세 화면에서 차단할 수 있어요."/> : <div className="message-list">{blocks.map(item => <article className="message-row" key={item.blockId}><div className="message-symbol"><Icon name="shield"/></div><div className="message-content"><div className="row-label">{item.mode === 'ALL' ? '익명과 닉네임 모두 차단' : '익명만 차단'}</div><p>{item.messageId ? `일기 ${item.messageId.slice(0, 8)}…에서 설정` : '차단된 사용자'}</p></div><button className="outline" onClick={() => void remove(item.blockId)}>차단 해제</button></article>)}</div>}</>
}
function PublicAlbum({ owner, viewer }: { owner?: Account; viewer?: Account | null }) {
  const { publicId } = useParams()
  return <PublicAlbumContent key={owner?.publicId ?? publicId ?? ''} owner={owner} viewer={viewer}/>
}
function PublicAlbumContent({ owner, viewer }: { owner?: Account; viewer?: Account | null }) {
  const params = useParams(); const publicId = owner?.publicId ?? params.publicId ?? ''; const [profile, setProfile] = useState<{ nickname: string } | null>(owner ?? null); const [page, setPage] = useState<AlbumPage | null>(null); const [error, setError] = useState(''); const [busy, setBusy] = useState(false); const [albumPage, setAlbumPage] = useState(0); const touchStart = useRef<{x:number;y:number} | null>(null); const [copied, setCopied] = useState(false)
  const url = `/api/profiles/${encodeURIComponent(publicId)}/album`
  const canEdit = Boolean(owner || (viewer?.publicId && viewer.publicId.toLowerCase() === publicId.toLowerCase()))
  useEffect(() => { if (!publicId) return; let cancelled = false; Promise.all([api<{ nickname: string }>(`/api/profiles/${encodeURIComponent(publicId)}`), api<AlbumPage>(url)]).then(([p, e]) => { if (!cancelled) { setProfile(p); setPage(e) } }).catch(err => { if (!cancelled) setError(errorMessage(err)) }); return () => { cancelled = true } }, [publicId, url])
  const [selectedEntry, setSelectedEntry] = useState<AlbumEntry | null>(null); const [editing, setEditing] = useState(false); const [editBusy, setEditBusy] = useState(false); const [editError, setEditError] = useState(''); const [editEntries, setEditEntries] = useState<AlbumEntry[]>([])
  async function nextAlbumPage() { if (!page || busy) return; const nextStart = (albumPage + 1) * 4; if (!page.nextCursor || page.items.length >= nextStart + 4) { if (nextStart < page.items.length) setAlbumPage(value => value + 1); return } setBusy(true); try { let cursor: string | null = page.nextCursor; let combined = page.items; while (cursor && combined.length < nextStart + 4) { const next: AlbumPage = await api<AlbumPage>(`${url}?cursor=${encodeURIComponent(cursor)}`); combined = [...combined, ...next.items]; cursor = next.nextCursor } setPage({ items: combined, nextCursor: cursor }); if (nextStart < combined.length) setAlbumPage(value => value + 1) } catch (err) { setError(errorMessage(err)) } finally { setBusy(false) } }
  async function refreshEditableAlbum() {
    const result = await fetchAlbumEntries(url)
    setPage(result)
    setEditEntries(result.items)
    setSelectedEntry(current => current ? result.items.find(entry => entry.id === current.id) ?? null : null)
    setAlbumPage(current => Math.min(current, Math.max(0, Math.ceil(result.items.length / 4) - 1)))
    return result
  }
  async function openEditor(entry: AlbumEntry) {
    if (!canEdit) return
    setSelectedEntry(entry); setEditing(true); setEditEntries([]); setEditBusy(true); setEditError('')
    try { await refreshEditableAlbum() } catch (err) { setEditError(errorMessage(err)) } finally { setEditBusy(false) }
  }
  async function editVisibility(visibility: AlbumVisibility) {
    if (!selectedEntry) return
    setEditBusy(true); setEditError('')
    try { await api(`/api/messages/${selectedEntry.id}/album`, { method: 'PUT', body: visibility }); await refreshEditableAlbum(); setEditing(false); setSelectedEntry(null) } catch (err) { setEditError(errorMessage(err)) } finally { setEditBusy(false) }
  }
  async function moveEntry(position: number) {
    if (!selectedEntry) return
    setEditBusy(true); setEditError('')
    try { await api(`/api/messages/${selectedEntry.id}/album/order`, { method: 'PUT', body: { position } }); await refreshEditableAlbum(); setAlbumPage(Math.floor((position - 1) / 4)) } catch (err) { setEditError(errorMessage(err)) } finally { setEditBusy(false) }
  }
  async function removeEntry() {
    if (!selectedEntry || !window.confirm('이 일기를 공개 앨범에서 제거할까요?')) return
    setEditBusy(true); setEditError('')
    try { await api(`/api/messages/${selectedEntry.id}/album`, { method: 'DELETE' }); await refreshEditableAlbum(); setEditing(false); setSelectedEntry(null) } catch (err) { setEditError(errorMessage(err)) } finally { setEditBusy(false) }
  }
  const entries = page?.items.slice(albumPage * 4, albumPage * 4 + 4) ?? []; const canGoNext = Boolean(page && ((albumPage + 1) * 4 < page.items.length || page.nextCursor))
  return <div className={`public-profile diary-view ${owner ? '' : 'shared-album'}`}>{!owner && <Brand/>}{error && <Notice>{error}</Notice>}{profile && <><header className="diary-profile-header"><div><span className="eyebrow">{profile.nickname.toUpperCase()}'S DIARY · OUR LITTLE MOMENTS</span><h1>우리의 기억이<br/><em>모이는 곳</em></h1><p>{profile.nickname}님의 다이어리를 함께 채워주세요.</p></div><div className="diary-profile-actions"><button className="outline" disabled={!publicId} onClick={() => void navigator.clipboard.writeText(`${window.location.origin}/p/${encodeURIComponent(publicId)}`).then(() => setCopied(true)).catch(() => setError('링크를 복사하지 못했어요.'))}>{copied ? '복사 완료' : '링크 공유'}</button>{owner ? <><NavLink className="outline" to="/profile">프로필 설정</NavLink><NavLink className="primary" to="/album">다이어리 관리</NavLink></> : <NavLink className="primary" to={`/p/${encodeURIComponent(publicId)}/write`}>마음 남기기</NavLink>}</div></header><section className="diary-book-area" aria-label={`${profile.nickname}님의 다이어리`}><div className="diary-book"><div className="diary-pages" aria-hidden="true"/><div className="diary-tabs" aria-hidden="true"><i/><i/><i/></div><div onTouchStart={e => { touchStart.current = { x: e.touches[0].clientX, y: e.touches[0].clientY } }} onTouchEnd={e => { if (!touchStart.current) return; const dx = e.changedTouches[0].clientX - touchStart.current.x; const dy = e.changedTouches[0].clientY - touchStart.current.y; touchStart.current = null; if (Math.abs(dx) < 50 || Math.abs(dx) <= Math.abs(dy) || busy) return; if (dx < 0 && canGoNext) void nextAlbumPage(); if (dx > 0) setAlbumPage(value => Math.max(0, value - 1)) }} className="diary-album public-album"><div className="album-page-heading"><span>OUR MOMENTS</span><span>✦ TOGETHER</span></div><div className="diary-grid">{entries.map((entry, index) => <div className="public-tile-wrap" key={entry.id}><button type="button" className="diary-tile public-tile" onClick={() => { setEditing(false); setSelectedEntry(entry) }} aria-label={`쪽지 ${albumPage * 4 + index + 1} 자세히 보기`}>{entry.imageUrl ? <img className="album-tile-image" src={entry.imageUrl} alt=""/> : <p className="album-tile-text">{entry.body}</p>}</button>{canEdit && <button type="button" className="diary-tile-edit" aria-label={`${albumPage * 4 + index + 1}번째 쪽지 편집`} onClick={() => void openEditor(entry)}><span className="diary-tile-edit-icon" aria-hidden="true">···</span></button>}</div>)}</div>{!publicId && <Empty title="공개 아이디를 설정해 주세요" description="프로필 설정에서 아이디를 만들면 다이어리를 공유할 수 있어요."/>}{page && page.items.length === 0 && <Empty title="아직 비어 있는 첫 페이지" description={owner ? '친구에게 다이어리를 공유해 마음을 모아보세요.' : '첫 번째 마음을 남겨보세요.'}/>}</div></div><div className="album-pagination"><button className="album-arrow" disabled={albumPage === 0 || busy} onClick={() => setAlbumPage(value => Math.max(0, value - 1))} aria-label="이전 앨범 페이지">←</button><span aria-live="polite">{String(albumPage + 1).padStart(2, '0')} {page?.nextCursor ? '' : `/ ${String(Math.max(1, Math.ceil((page?.items.length ?? 0) / 4))).padStart(2, '0')}`}</span><button className="album-arrow" disabled={!canGoNext || busy} onClick={() => void nextAlbumPage()} aria-label="다음 앨범 페이지">{busy ? '…' : '→'}</button></div><p className="swipe-hint">옆으로 밀어 페이지를 넘겨보세요</p>{!owner && <NavLink className="primary diary-write-cta" to={`/p/${encodeURIComponent(publicId)}/write`}>나도 한마디 남기기 <Icon name="arrow" size={16}/></NavLink>}</section>{selectedEntry && !editing && <MemoryPreviewDialog entry={selectedEntry} onClose={() => setSelectedEntry(null)}/>} {selectedEntry && editing && <AlbumEditDialog key={selectedEntry.id} entry={selectedEntry} position={Math.max(1, (editEntries.length ? editEntries : page?.items ?? []).findIndex(entry => entry.id === selectedEntry.id) + 1)} total={editEntries.length} orderReady={editEntries.length > 0} busy={editBusy} error={editError} onClose={() => { setEditing(false); setSelectedEntry(null); setEditError('') }} onSave={show => void editVisibility(show)} onMove={position => void moveEntry(position)} onRemove={() => void removeEntry()}/>}</>}</div>
}

function PublicWrite({ account }: { account: Account | null }) {
  const [today] = useState(() => date(new Date().toISOString()))
  const { publicId = '' } = useParams(); const [profile, setProfile] = useState<{ nickname: string } | null>(null); const [guestSelected, setGuestSelected] = useState(false); const [name, setName] = useState(''); const [body, setBody] = useState(''); const { image, preview, setImage } = useImagePreview(); const [sent, setSent] = useState(false); const [busy, setBusy] = useState(false); const [error, setError] = useState('')
  useEffect(() => { api<{ nickname: string }>(`/api/profiles/${encodeURIComponent(publicId)}`).then(setProfile).catch(err => setError(errorMessage(err))) }, [publicId])
  async function sendGuest(event: FormEvent) { event.preventDefault(); if (!name.trim()) { setError('닉네임이나 이름을 꼭 적어주세요.'); return } setBusy(true); setError(''); try { const payload = { recipientPublicId: publicId, senderName: name.trim(), body, anonymous: true }; const form = new FormData(); if (image) { Object.entries(payload).forEach(([key, value]) => form.append(key, String(value))); form.append('image', image) } await api('/api/messages/public', { method: 'POST', key: crypto.randomUUID(), body: image ? form : payload }); setSent(true); setBody(''); setImage(null) } catch (err) { setError(errorMessage(err)) } finally { setBusy(false) } }
  if (sent) return <main className="main-content public-profile"><Brand/><SentConfirmation account={account} returnTo={`/p/${encodeURIComponent(publicId)}`}/></main>
  return <main className="main-content public-profile public-write-screen"><Brand/><NavLink className="back-link public-back" to={`/p/${encodeURIComponent(publicId)}`}>← 다이어리로 돌아가기</NavLink>{error && <Notice>{error}</Notice>}{profile && <><PageHeader eyebrow="SEND A DIARY" title={`${profile.nickname}님에게 일기 보내기`} subtitle={`2026 ${profile.nickname}의 다이어리에 마음을 남겨주세요.`}/>{!guestSelected ? <div className="send-mode-grid"><button className="send-mode-card" onClick={() => setGuestSelected(true)}><b>비회원으로 보내기</b><small>로그인 없이 이름을 적고 바로 마음을 전해요.</small><Icon name="arrow" size={17}/></button><NavLink className="send-mode-card" to={account ? `/write?to=${encodeURIComponent(publicId)}` : `/?next=${encodeURIComponent(`/p/${publicId}/write`)}`}><b>회원으로 보내기</b><small>내 닉네임으로 보내고 보낸 일기도 확인할 수 있어요.</small><Icon name="arrow" size={17}/></NavLink></div> : <form className="live-compose" onSubmit={sendGuest}><div className="recipient-lock"><span className="recipient-label">받는 사람</span><div className="recipient-identity"><strong>{profile.nickname}</strong><span>@{publicId}</span></div><small>공유 링크로 지정된 받는 사람은 변경할 수 없어요.</small></div><div className="diary-editor"><div className="diary-date">{today}</div><div className="diary-dear">Dear, <strong>{profile.nickname}</strong></div><label className={`diary-image-input ${preview ? 'has-image' : ''}`}>{preview ? <img src={preview} alt="첨부 이미지 미리보기"/> : <span>＋ 사진을 추가해 주세요</span>}<input type="file" accept="image/jpeg,image/png" onChange={event => setImage(event.target.files?.[0] ?? null)}/></label>{image && <button type="button" className="text-button image-remove" onClick={() => { setImage(null); document.querySelectorAll<HTMLInputElement>('.diary-image-input input').forEach(input => { input.value = '' }) }}>사진 삭제</button>}<textarea className="diary-body-input" value={body} onChange={event => setBody(event.target.value)} required maxLength={1000} placeholder="전하고 싶은 마음을 적어주세요."/><div className="diary-from"><span>From.</span><input value={name} required maxLength={30} onChange={event => setName(event.target.value)} placeholder="이름이나 닉네임을 입력해 주세요"/></div></div><p className="hint">작성한 내용은 받는 사람에게 이 모습 그대로 보여요.</p><div className="compose-actions"><button type="button" className="outline" onClick={() => setGuestSelected(false)}>방식 다시 선택</button><button className="primary" disabled={busy || !name.trim() || !body.trim()}>{busy ? '보내는 중' : '일기 보내기'} <Icon name="arrow" size={16}/></button></div></form>}</>}</main>
}
async function fetchAlbumEntries(url: string): Promise<AlbumPage> {
  let cursor: string | null = null
  const items: AlbumEntry[] = []
  do {
    const next: AlbumPage = await api<AlbumPage>(`${url}${cursor ? `?cursor=${encodeURIComponent(cursor)}` : ''}`)
    items.push(...next.items)
    cursor = next.nextCursor
  } while (cursor)
  return { items, nextCursor: null }
}

function AlbumManager({ account }: { account: Account }) {
  return <AlbumManagerContent key={account.publicId ?? ''} account={account}/>
}
function AlbumManagerContent({ account }: { account: Account }) {
  const [page, setPage] = useState<AlbumPage | null>(null); const [error, setError] = useState(''); const [busy, setBusy] = useState(Boolean(account.publicId)); const [selectedId, setSelectedId] = useState<string | null>(null); const [editing, setEditing] = useState(false); const [dialogError, setDialogError] = useState(''); const [albumPage, setAlbumPage] = useState(0)
  const url = `/api/profiles/${encodeURIComponent(account.publicId ?? '')}/album`
  async function load() { setBusy(true); try { const result = await fetchAlbumEntries(url); setPage(result); setAlbumPage(old => Math.min(old, Math.max(0, Math.ceil(result.items.length / 4) - 1))); setError('') } finally { setBusy(false) } }
  useEffect(() => { if (!account.publicId) return; let cancelled = false; fetchAlbumEntries(url).then(result => { if (!cancelled) { setPage(result); setAlbumPage(old => Math.min(old, Math.max(0, Math.ceil(result.items.length / 4) - 1))); setError('') } }).catch(err => { if (!cancelled) setError(errorMessage(err)) }).finally(() => { if (!cancelled) setBusy(false) }); return () => { cancelled = true } }, [account.publicId, url])
  async function move(id: string, position: number) { setBusy(true); setDialogError(''); try { await api(`/api/messages/${id}/album/order`, { method: 'PUT', body: { position } }); await load(); setAlbumPage(Math.floor((position - 1) / 4)) } catch (err) { setDialogError(errorMessage(err)); setBusy(false) } }
  async function visibility(entry: AlbumEntry, visibility: AlbumVisibility) { setBusy(true); setDialogError(''); try { await api(`/api/messages/${entry.id}/album`, { method: 'PUT', body: visibility }); await load(); setEditing(false); setSelectedId(null) } catch (err) { setDialogError(errorMessage(err)); setBusy(false) } }
  async function remove(id: string) { if (!window.confirm('이 일기를 공개 앨범에서 제거할까요?')) return; setBusy(true); setDialogError(''); try { await api(`/api/messages/${id}/album`, { method: 'DELETE' }); await load(); setSelectedId(null) } catch (err) { setDialogError(errorMessage(err)); setBusy(false) } }
  const selected = page?.items.find(entry => entry.id === selectedId); const selectedIndex = page?.items.findIndex(entry => entry.id === selectedId) ?? -1; const entries = page?.items.slice(albumPage * 4, albumPage * 4 + 4) ?? [];
  return <><PageHeader eyebrow="YOUR ALBUM" title="앨범 관리" subtitle="일기를 선택해 순서와 표시 내용을 설정해요."/>{!account.publicId ? <Notice>먼저 내 프로필에서 공개 아이디를 설정해 주세요.</Notice> : <><NavLink className="text-button" to="/inbox">받은 일기에서 선택하기</NavLink>{error && <Notice>{error}</Notice>}<p className="hint manager-instruction">일기를 누르면 자세히 볼 수 있고, ··· 버튼으로 공개 설정을 바꿀 수 있어요.</p><section className="diary-album manager-album"><div className="diary-grid">{entries.map((entry, i) => <div className="manager-tile-wrap" key={entry.id}><button type="button" className={`diary-tile manager-tile ${selectedId === entry.id ? 'is-selected' : ''}`} aria-label={`${albumPage * 4 + i + 1}번째 일기 자세히 보기`} onClick={() => { setDialogError(''); setEditing(false); setSelectedId(entry.id) }}>{entry.imageUrl ? <img className="album-tile-image" src={entry.imageUrl} alt=""/> : <p className="album-tile-text">{entry.body}</p>}</button><button type="button" className="diary-tile-edit" disabled={busy} aria-label={`${albumPage * 4 + i + 1}번째 일기 편집`} onClick={() => { setDialogError(''); setSelectedId(entry.id); setEditing(true) }}><span className="diary-tile-edit-icon" aria-hidden="true">···</span></button></div>)}</div>{page && !page.items.length && <Empty title="앨범에 담긴 일기가 없어요" description="받은 일기에서 공개할 일기를 선택해 주세요."/>}<div className="album-pagination"><button className="album-arrow" disabled={busy || albumPage === 0} onClick={() => setAlbumPage(value => value - 1)} aria-label="이전 앨범 페이지">←</button><span>{albumPage + 1}</span><button className="album-arrow" disabled={busy || !page || (albumPage + 1) * 4 >= page.items.length} onClick={() => setAlbumPage(value => value + 1)} aria-label="다음 앨범 페이지">→</button></div></section>{selected && !editing && <MemoryPreviewDialog entry={selected} onClose={() => setSelectedId(null)}/>} {selected && editing && <AlbumEditDialog key={selected.id} entry={selected} position={selectedIndex + 1} total={page?.items.length ?? 0} busy={busy} error={dialogError} onClose={() => { setEditing(false); setSelectedId(null); setDialogError('') }} onSave={show => void visibility(selected, show)} onMove={position => void move(selected.id, position)} onRemove={() => void remove(selected.id)}/>}</>}</>
}

function App() {
  const location = useLocation(); const navigate = useNavigate()
  const [account, setAccount] = useState<Account | null>(null); const [checking, setChecking] = useState(true); const [connectionError, setConnectionError] = useState('')
  const [slowConnection, setSlowConnection] = useState(false)
  useEffect(() => { if (!checking) return; const timer = window.setTimeout(() => setSlowConnection(true), 5000); return () => window.clearTimeout(timer) }, [checking])
  const refresh = useCallback(async () => { const current = await api<Account>('/api/me'); setAccount(current); setConnectionError('') }, [])
  const [connectionAttempt, setConnectionAttempt] = useState(0)
  useEffect(() => {
    const controller = new AbortController()
    setChecking(true); setConnectionError(''); setSlowConnection(false)
    waitForBackend(controller.signal).then(() => api<Account>('/api/me')).then(current => { if (!controller.signal.aborted) setAccount(current) }).catch(err => { if (!controller.signal.aborted && (!(err instanceof ApiError) || err.status !== 401)) setConnectionError('서버에 연결하지 못했어요. 잠시 후 다시 시도해 주세요.') }).finally(() => { if (!controller.signal.aborted) setChecking(false) })
    return () => controller.abort()
  }, [connectionAttempt])
  useEffect(() => {
    if (!account || new URLSearchParams(location.search).get('kakao') !== 'success') return
    let next = '/'
    try { next = safeNextPath(window.sessionStorage.getItem('deardiary.kakao.next')); window.sessionStorage.removeItem('deardiary.kakao.next') } catch { /* Use the home page when storage is unavailable. */ }
    navigate(next, { replace: true })
  }, [account, location.search, navigate])
  async function logout() { await api('/api/logout', { method: 'POST' }); setAccount(null); navigate('/', { replace: true }) }
  if (connectionError) return <div className="app-loading"><div>Dear Diary<span>.</span></div><p role="alert">{connectionError}</p><button className="outline" onClick={() => setConnectionAttempt(value => value + 1)}>다시 연결</button></div>
  if (checking) return <div className="app-loading"><div>Dear Diary<span>.</span></div><p role="status">{slowConnection ? '서버를 준비하고 있어요. 오랜만에 방문하면 1분 정도 걸릴 수 있어요.' : '연결하는 중이에요.'}</p></div>
  if (location.pathname.startsWith('/p/')) return <Routes><Route path="/p/:publicId" element={<PublicAlbum viewer={account}/>}/><Route path="/p/:publicId/write" element={<PublicWrite account={account}/>}/></Routes>
  if (!account) return <>{connectionError && <div className="connection-alert" role="alert">{connectionError}</div>}<Auth onLogin={refresh}/></>
  return <Shell account={account} onLogout={logout}><Routes><Route path="/" element={<PublicAlbum owner={account}/>}/><Route path="/inbox" element={<MessageList key="inbox" type="inbox"/>}/><Route path="/inbox/:id" element={<Detail/>}/><Route path="/outbox" element={<MessageList key="sent" type="sent"/>}/><Route path="/write" element={<Write account={account}/>}/><Route path="/sent" element={<SentConfirmation account={account}/>}/><Route path="/album" element={<AlbumManager account={account}/>}/><Route path="/profile" element={<Profile account={account} onRefresh={refresh}/>}/><Route path="/blocks" element={<Blocks/>}/><Route path="*" element={<Empty title="페이지를 찾을 수 없어요" description="주소를 확인해 주세요."/>}/></Routes></Shell>
}
export default App
