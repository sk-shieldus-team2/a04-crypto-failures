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
 * 내 결제 내역 조회 — 조치본
 *
 * [조치] 결제 내역에는 카드 식별용 끝 4자리만 마스킹해서 싣는다. 암호문은 아예 조회하지 않는다.
 * [조치] Cache-Control: no-store
 */
@WebServlet("/api/payments")
public class PaymentsServlet extends HttpServlet {

    private final ObjectMapper mapper = new ObjectMapper();

    static class Payment {
        public long paymentId;
        public String cardNo;          // 마스킹: **** **** **** 3456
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
        resp.setHeader("Cache-Control", "no-store");

        Jwt.Claims claims = auth(req);
        if (claims == null) {
            resp.setStatus(401);
            resp.getWriter().write("{\"error\":\"로그인 필요\"}");
            return;
        }

        String sql = "SELECT p.payment_id, c.card_last4, p.merchant_name, p.merchant_category, p.amount,"
                + " TO_CHAR(p.paid_at, 'YYYY-MM-DD HH24:MI') AS paid_at, p.installment, p.payment_status"
                + " FROM payment p"
                + " JOIN credit c ON c.card_id = p.card_id"
                + " JOIN users u ON u.id = c.user_id"
                + " WHERE u.username = ? ORDER BY p.paid_at DESC, p.payment_id DESC";

        List<Payment> list = new ArrayList<>();
        try (Connection conn = Db.conn();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, claims.sub);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Payment p = new Payment();
                    p.paymentId = rs.getLong("payment_id");
                    p.cardNo = Crypto.maskCard(rs.getString("card_last4"));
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
            log("결제 내역 조회 실패", e);
            resp.setStatus(500);
            resp.getWriter().write("{\"error\":\"결제 내역을 불러오지 못했습니다\"}");
            return;
        }

        resp.getWriter().write(mapper.writeValueAsString(list));
    }

    private Jwt.Claims auth(HttpServletRequest req) {
        String h = req.getHeader("Authorization");
        if (h == null || !h.startsWith("Bearer ")) return null;
        return Jwt.verify(h.substring(7).trim());
    }
}
