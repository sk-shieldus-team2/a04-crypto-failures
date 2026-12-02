package com.team2;

import com.fasterxml.jackson.databind.ObjectMapper;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;

/**
 * 내 결제 내역 조회 — 취약본
 *
 * [A04] 결제 내역마다 결제에 쓴 카드번호를 평문 전체로 붙여서 내려준다.
 *       화면에는 가맹점·금액만 필요한데 카드번호까지 응답에 실려,
 *       브라우저 캐시·프록시 로그·개발자도구에 그대로 남는다.
 * [BOLA] userId 파라미터를 받아 해당 사용자의 결제내역을 조회한다.
 *        로그인 여부만 확인하고, 그 데이터가 요청자 본인 것인지 검증하지 않는다 (CWE-639).
 */
@WebServlet("/api/payments")
public class PaymentsServlet extends HttpServlet {

    private final ObjectMapper mapper = new ObjectMapper();

    static class Payment {
        public long paymentId;
        public String cardNo;          // 평문 전체 노출
        public String merchantName;
        public String merchantCategory;
        public long amount;
        public String paidAt;
        public int installment;
        public String paymentStatus;
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        resp.setContentType("application/json; charset=UTF-8");

        Jwt.Claims claims = auth(req);
        if (claims == null) {
            resp.setStatus(401);
            resp.getWriter().write("{\"error\":\"로그인 필요\"}");
            return;
        }

        String userId = req.getParameter("userId");
        String lookup = (userId != null && !userId.isEmpty()) ? userId : claims.sub;

        String sql = "SELECT p.payment_id, c.card_no, p.merchant_name, p.merchant_category, p.amount,"
                + " TO_CHAR(p.paid_at, 'YYYY-MM-DD HH24:MI') AS paid_at, p.installment, p.payment_status"
                + " FROM payment p"
                + " JOIN credit c ON c.card_id = p.card_id"
                + " JOIN users u ON u.id = c.user_id"
                + " WHERE u.username = ? ORDER BY p.paid_at DESC, p.payment_id DESC";

        List<Payment> list = new ArrayList<>();
        try (Connection conn = Db.conn();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, lookup);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Payment p = new Payment();
                    p.paymentId = rs.getLong("payment_id");
                    p.cardNo = rs.getString("card_no");
                    p.merchantName = rs.getString("merchant_name");
                    p.merchantCategory = rs.getString("merchant_category");
                    p.amount = rs.getLong("amount");
                    p.paidAt = rs.getString("paid_at");
                    p.installment = rs.getInt("installment");
                    p.paymentStatus = rs.getString("payment_status");
                    list.add(p);
                }
            }
        } catch (Exception e) {
            throw new IOException(e);
        }

        resp.getWriter().write(mapper.writeValueAsString(list));
    }

    private Jwt.Claims auth(HttpServletRequest req) {
        String h = req.getHeader("Authorization");
        if (h == null || !h.startsWith("Bearer ")) return null;
        return Jwt.verify(h.substring(7).trim());
    }
}
