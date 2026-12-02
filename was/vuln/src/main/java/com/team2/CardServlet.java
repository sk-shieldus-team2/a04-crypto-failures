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
 * 내 카드 목록 조회 — 취약본
 *
 * [A04] 카드번호·CVC·계좌번호가 DB에 평문으로 저장돼 있고 (CWE-312)
 *       API 응답에도 마스킹 없이 그대로 내려간다 (CWE-359).
 *       DB 덤프나 응답 스니핑 한 번이면 카드 정보 전체가 유출된다.
 * [BOLA] userId 파라미터를 받아 해당 사용자의 카드를 조회한다.
 *        로그인 여부만 확인하고, 그 데이터가 요청자 본인 것인지 검증하지 않는다 (CWE-639).
 */
@WebServlet("/api/cards")
public class CardServlet extends HttpServlet {

    private final ObjectMapper mapper = new ObjectMapper();

    static class Card {
        public long cardId;
        public String cardNo;      // 평문 전체 노출
        public String cvc;         // 저장 자체가 금지된 값까지 노출
        public String accountNo;   // 평문 전체 노출
        public String brand;
        public String expiry;
        public String productName;
        public String cardType;
        public String cardStatus;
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

        String sql = "SELECT c.card_id, c.card_no, c.cvc, c.account_no, c.brand, c.expiry,"
                + " c.product_name, c.card_type, c.card_status"
                + " FROM credit c JOIN users u ON u.id = c.user_id"
                + " WHERE u.username = ? ORDER BY c.card_id";

        List<Card> cards = new ArrayList<>();
        try (Connection conn = Db.conn();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, lookup);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Card c = new Card();
                    c.cardId = rs.getLong("card_id");
                    c.cardNo = rs.getString("card_no");
                    c.cvc = rs.getString("cvc");
                    c.accountNo = rs.getString("account_no");
                    c.brand = rs.getString("brand");
                    c.expiry = rs.getString("expiry");
                    c.productName = rs.getString("product_name");
                    c.cardType = rs.getString("card_type");
                    c.cardStatus = rs.getString("card_status");
                    cards.add(c);
                }
            }
        } catch (Exception e) {
            throw new IOException(e);
        }

        resp.getWriter().write(mapper.writeValueAsString(cards));
    }

    private Jwt.Claims auth(HttpServletRequest req) {
        String h = req.getHeader("Authorization");
        if (h == null || !h.startsWith("Bearer ")) return null;
        return Jwt.verify(h.substring(7).trim());
    }
}
