import { NavLink, Route, Routes } from 'react-router-dom'
import './App.css'

function PlaceholderPage({ title, description }: { title: string; description: string }) {
  return (
    <section className="panel">
      <p className="eyebrow">DearDiary</p>
      <h1>{title}</h1>
      <p>{description}</p>
    </section>
  )
}

function App() {
  return (
    <div className="app-shell">
      <header className="app-header">
        <NavLink className="brand" to="/">DearDiary</NavLink>
        <nav aria-label="주요 메뉴">
          <NavLink to="/write">쪽지 쓰기</NavLink>
          <NavLink to="/inbox">받은 쪽지</NavLink>
          <NavLink to="/outbox">보낸 쪽지</NavLink>
        </nav>
      </header>
      <main>
        <Routes>
          <Route path="/" element={<PlaceholderPage title="마음을 담은 한 통" description="DearDiary의 기본 실행 환경이 준비되었습니다. 핵심 쪽지 흐름부터 차례로 구현합니다." />} />
          <Route path="/write" element={<PlaceholderPage title="쪽지 쓰기" description="수신자 확인과 작성 기능이 들어갈 자리입니다." />} />
          <Route path="/inbox" element={<PlaceholderPage title="받은 쪽지" description="받은 쪽지 목록과 읽음 기능이 들어갈 자리입니다." />} />
          <Route path="/outbox" element={<PlaceholderPage title="보낸 쪽지" description="보낸 쪽지 목록이 들어갈 자리입니다." />} />
          <Route path="*" element={<PlaceholderPage title="페이지를 찾을 수 없어요" description="주소를 확인하고 다시 이동해 주세요." />} />
        </Routes>
      </main>
    </div>
  )
}

export default App
