import { useEffect, useState } from 'react'

const API = '/app/api'

type Payment = {
  paymentId: number
  cardNo: string
  merchantName: string
  merchantCategory: string
  amount: number
  paidAt: string
  installment: number
  paymentStatus: string
}

export default function Payments({ token }: { token: string }) {
  const [payments, setPayments] = useState<Payment[]>([])
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(false)
  const [targetUser, setTargetUser] = useState('')

  async function loadPayments(userId?: string) {
    setError('')
    setLoading(true)
    try {
      const params = userId ? `?userId=${encodeURIComponent(userId)}` : ''
      const res = await fetch(`${API}/payments${params}`, {
        headers: { Authorization: `Bearer ${token}` },
      })
      if (!res.ok) {
        setError(`조회 실패 (HTTP ${res.status})`)
        setPayments([])
        return
      }
      setPayments(await res.json())
    } catch (e) {
      setError('서버 연결 실패: ' + String(e))
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    loadPayments()
  }, [])

  function statusClass(s: string) {
    return s === '승인' ? 'pay-approved' : 'pay-cancelled'
  }

  return (
    <div className="payments-page">
      <div className="page-head">
        <h2 className="page-title">결제내역</h2>
      </div>

      <div className="bola-test-box">
        <span className="bola-label">다른 사용자 조회 (BOLA 테스트)</span>
        <div className="bola-row">
          <input
            className="bola-input"
            placeholder="username (예: lee, admin)"
            value={targetUser}
            onChange={e => setTargetUser(e.target.value)}
            onKeyDown={e => e.key === 'Enter' && loadPayments(targetUser || undefined)}
          />
          <button className="btn btn-sm btn-danger" onClick={() => loadPayments(targetUser || undefined)}>
            조회
          </button>
          <button className="btn btn-sm" onClick={() => { setTargetUser(''); loadPayments() }}>
            내 내역으로 복귀
          </button>
        </div>
      </div>

      {error && <p className="card-error">{error}</p>}
      {loading && <p className="card-loading">불러오는 중...</p>}

      <div className="panel pay-table-wrap">
        <table className="pay-table">
          <thead>
            <tr>
              <th>일시</th>
              <th>가맹점</th>
              <th>업종</th>
              <th>카드번호</th>
              <th className="text-right">금액</th>
              <th>할부</th>
              <th>상태</th>
            </tr>
          </thead>
          <tbody>
            {payments.length === 0 && !loading && (
              <tr><td colSpan={7} className="empty">결제내역이 없습니다.</td></tr>
            )}
            {payments.map(p => (
              <tr key={p.paymentId}>
                <td className="pay-date">{p.paidAt}</td>
                <td>{p.merchantName}</td>
                <td className="pay-cat">{p.merchantCategory}</td>
                <td className="pay-cardno">{p.cardNo}</td>
                <td className="text-right pay-amount">{p.amount.toLocaleString()}원</td>
                <td>{p.installment === 0 ? '일시불' : `${p.installment}개월`}</td>
                <td><span className={`pay-status ${statusClass(p.paymentStatus)}`}>{p.paymentStatus}</span></td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  )
}
