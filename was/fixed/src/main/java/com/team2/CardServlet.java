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
 * 내 카드 목록 조회 — 조치본
 *
 * [조치] 카드번호·계좌번호는 DB에 AES-256-GCM 암호문으로만 저장 (Crypto)
 * [조치] 화면 표시에 필요한 건 끝 4자리뿐 → 별도 컬럼 card_last4 로 마스킹해서 응답.
 *        목록 조회에서는 복호화 자체를 하지 않는다 (필요 최소한의 복호화).
 * [조치] CVC 는 승인 후 저장 금지(PCI DSS 3.3.1) → 컬럼 자체를 없앴고 응답에도 없다.
 * [조치] 계좌번호는 끝 4자리만 복호화 후 마스킹.
 * [조치] Cache-Control: no-store → 브라우저·프록시 캐시에 남지 않게 한다.
 */
@WebServlet("/api/cards")
public class CardServlet extends HttpServlet {

    private final ObjectMapper mapper = new ObjectMapper();

    static class Card {
        public long cardId;
        public String cardNo;      // 마스킹: **** **** **** 3456
        public String accountNo;   // 마스킹: ***-***-**3333
        public String brand;
        public String expiry;
        public String productName;
        public String cardType;
        public String cardStatus;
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

        String sql = "SELECT c.card_id, c.card_last4, c.account_no_enc, c.brand, c.expiry,"
                + " c.product_name, c.card_type, c.card_status"
                + " FROM credit c JOIN users u ON u.id = c.user_id"
                + " WHERE u.username = ? ORDER BY c.card_id";

        List<Card> cards = new ArrayList<>();
        try (Connection conn = Db.conn();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, claims.sub);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Card c = new Card();
                    c.cardId = rs.getLong("card_id");
                    c.cardNo = Crypto.maskCard(rs.getString("card_last4"));
                    c.accountNo = maskAccount(Crypto.decrypt(rs.getString("account_no_enc"), "credit.account_no"));
                    c.brand = rs.getString("brand");
                    c.expiry = rs.getString("expiry");
                    c.productName = rs.getString("product_name");
                    c.cardType = rs.getString("card_type");
                    c.cardStatus = rs.getString("card_status");
                    cards.add(c);
                }
            }
        } catch (Exception e) {
            log("카드 조회 실패", e);   // 상세 원인은 서버 로그에만
            resp.setStatus(500);
            resp.getWriter().write("{\"error\":\"카드 정보를 불러오지 못했습니다\"}");
            return;
        }

        resp.getWriter().write(mapper.writeValueAsString(cards));
    }

    /** 숫자만 남겨 끝 4자리만 보이게 한다. 예) 110-222-333333 → ***-***-**3333 */
    static String maskAccount(String plain) {
        if (plain == null) return null;
        String digits = plain.replaceAll("[^0-9]", "");
        if (digits.length() < 4) return "****";
        return "***-***-**" + digits.substring(digits.length() - 4);
    }

    private Jwt.Claims auth(HttpServletRequest req) {
        String h = req.getHeader("Authorization");
        if (h == null || !h.startsWith("Bearer ")) return null;
        return Jwt.verify(h.substring(7).trim());
    }
}
