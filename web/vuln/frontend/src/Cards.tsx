import { useEffect, useState } from 'react'

const API = '/app/api'

type Card = {
  cardId: number
  cardNo: string
  cvc: string
  accountNo: string
  brand: string
  expiry: string
  productName: string
  cardType: string
  cardStatus: string
}

export default function Cards({ token }: { token: string }) {
  const [cards, setCards] = useState<Card[]>([])
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(false)
  const [targetUser, setTargetUser] = useState('')

  async function loadCards(userId?: string) {
    setError('')
    setLoading(true)
    try {
      const params = userId ? `?userId=${encodeURIComponent(userId)}` : ''
      const res = await fetch(`${API}/cards${params}`, {
        headers: { Authorization: `Bearer ${token}` },
      })
      if (!res.ok) {
        setError(`조회 실패 (HTTP ${res.status})`)
        setCards([])
        return
      }
      setCards(await res.json())
    } catch (e) {
      setError('서버 연결 실패: ' + String(e))
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    loadCards()
  }, [])

  function brandColor(brand: string) {
    if (brand?.toUpperCase().includes('VISA')) return '#1a1f71'
    if (brand?.toUpperCase().includes('MASTER')) return '#eb001b'
    return '#333'
  }

  return (
    <div className="cards-page">
      <div className="page-head">
        <h2 className="page-title">내 카드</h2>
      </div>

      <div className="bola-test-box">
        <span className="bola-label">다른 사용자 조회 (BOLA 테스트)</span>
        <div className="bola-row">
          <input
            className="bola-input"
            placeholder="username (예: lee, admin)"
            value={targetUser}
            onChange={e => setTargetUser(e.target.value)}
            onKeyDown={e => e.key === 'Enter' && loadCards(targetUser || undefined)}
          />
          <button className="btn btn-sm btn-danger" onClick={() => loadCards(targetUser || undefined)}>
            조회
          </button>
          <button className="btn btn-sm" onClick={() => { setTargetUser(''); loadCards() }}>
            내 카드로 복귀
          </button>
        </div>
      </div>

      {error && <p className="card-error">{error}</p>}
      {loading && <p className="card-loading">불러오는 중...</p>}

      <div className="card-grid">
        {cards.length === 0 && !loading && !error && (
          <div className="empty">등록된 카드가 없습니다.</div>
        )}
        {cards.map(c => (
          <div key={c.cardId} className="credit-card" style={{ borderLeftColor: brandColor(c.brand) }}>
            <div className="cc-top">
              <span className="cc-brand">{c.brand}</span>
              <span className={`cc-status ${c.cardStatus === '정상' ? 'active' : 'inactive'}`}>
                {c.cardStatus}
              </span>
            </div>
            <div className="cc-number">{c.cardNo}</div>
            <div className="cc-details">
              <div className="cc-detail-item">
                <span className="cc-label">유효기간</span>
                <span className="cc-value">{c.expiry}</span>
              </div>
              <div className="cc-detail-item">
                <span className="cc-label">CVC</span>
                <span className="cc-value cc-cvc">{c.cvc}</span>
              </div>
              <div className="cc-detail-item">
                <span className="cc-label">계좌번호</span>
                <span className="cc-value">{c.accountNo}</span>
              </div>
            </div>
            <div className="cc-bottom">
              <span className="cc-product">{c.productName}</span>
              <span className="cc-type">{c.cardType}</span>
            </div>
          </div>
        ))}
      </div>
    </div>
  )
}
