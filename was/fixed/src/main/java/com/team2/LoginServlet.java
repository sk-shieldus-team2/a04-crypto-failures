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

/**
 * 로그인 — 조치본
 *
 * [조치] 비밀번호를 SQL 로 비교하지 않고, 아이디로 해시만 꺼내 Passwords.verify 로 검증
 *        (평문 비교 제거 + 문자열 이어붙인 SQL 제거 → PreparedStatement)
 * [조치] 아이디 없음 / 비밀번호 틀림을 같은 메시지·같은 처리 시간으로 응답 → 계정 존재 여부 노출 차단
 */
@WebServlet("/api/login")
public class LoginServlet extends HttpServlet {

    private final ObjectMapper mapper = new ObjectMapper();

    static class LoginRequest {
        public String username;
        public String password;
    }

    static class LoginResponse {
        public String token;
        public String role;
        public long userId;
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws IOException {
        response.setContentType("application/json; charset=UTF-8");
        response.setHeader("Cache-Control", "no-store");

        LoginRequest body = mapper.readValue(request.getReader(), LoginRequest.class);
        String username = (body == null) ? null : body.username;
        String password = (body == null) ? null : body.password;
        if (username == null || password == null) {
            fail(response);
            return;
        }

        long userId = -1;
        String dbUser = null;
        String role = null;
        String hash = null;
        try (Connection conn = Db.conn();
             PreparedStatement ps = conn.prepareStatement(
                     "SELECT id, username, role, password_hash FROM users WHERE username = ? AND status = '정상'")) {
            ps.setString(1, username);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    userId = rs.getLong("id");
                    dbUser = rs.getString("username");
                    role = rs.getString("role");
                    hash = rs.getString("password_hash");
                }
            }
        } catch (Exception e) {
            throw new IOException(e);
        }

        // hash 가 null(아이디 없음)이어도 verify 안에서 더미 해시로 같은 비용을 치른다
        if (!Passwords.verify(password, hash)) {
            fail(response);
            return;
        }

        try {
            LoginResponse out = new LoginResponse();
            out.token = Jwt.sign(dbUser, role);
            out.role = role;
            out.userId = userId;
            response.getWriter().write(mapper.writeValueAsString(out));
        } catch (Exception e) {
            throw new IOException(e);
        }
    }

    private void fail(HttpServletResponse response) throws IOException {
        response.setStatus(401);
        response.getWriter().write("{\"error\":\"아이디 또는 비밀번호가 올바르지 않습니다\"}");
    }
}
