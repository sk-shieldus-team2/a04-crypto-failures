package com.team2.security;

import javax.servlet.*;
import javax.servlet.http.*;
import javax.xml.parsers.*;
import org.w3c.dom.*;
import org.xml.sax.InputSource;
import java.io.*;
import java.util.*;

/* WS-AT WorkContext whitelist filter: only weblogic/javax/oracle classes allowed */
public class WsatWhitelistFilter implements Filter {

    private static final String[] SAFE_PREFIXES = {
        "weblogic.", "javax.", "oracle."
    };

    @Override
    public void init(FilterConfig config) throws ServletException {
        System.out.println("[team2-filter] WS-AT whitelist filter loaded");
    }

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest httpReq = (HttpServletRequest) request;
        HttpServletResponse httpRes = (HttpServletResponse) response;

        if (!"POST".equalsIgnoreCase(httpReq.getMethod())) {
            chain.doFilter(request, response);
            return;
        }

        byte[] body = drain(httpReq.getInputStream());

        if (hasForbiddenClass(body)) {
            httpRes.sendError(HttpServletResponse.SC_FORBIDDEN, "Blocked by WS-AT whitelist filter");
            return;
        }

        chain.doFilter(new RereadableRequest(httpReq, body), response);
    }

    private boolean hasForbiddenClass(byte[] xml) {
        try {
            DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
            dbf.setNamespaceAware(true);
            dbf.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            Document doc = dbf.newDocumentBuilder()
                    .parse(new InputSource(new ByteArrayInputStream(xml)));
            return scan(doc.getDocumentElement());
        } catch (Exception e) {
            System.out.println("[team2-filter] BLOCKED -- XML parse error: " + e.getMessage());
            return true;
        }
    }

    private boolean scan(Node node) {
        if (node == null) return false;
        if (node.getNodeType() == Node.ELEMENT_NODE) {
            String tag = node.getLocalName() != null ? node.getLocalName() : node.getNodeName();
            if ("object".equals(tag)) {
                String cls = ((Element) node).getAttribute("class");
                if (!cls.isEmpty() && !isSafe(cls)) {
                    System.out.println("[team2-filter] BLOCKED class: " + cls);
                    return true;
                }
            }
        }
        NodeList ch = node.getChildNodes();
        for (int i = 0; i < ch.getLength(); i++) {
            if (scan(ch.item(i))) return true;
        }
        return false;
    }

    private boolean isSafe(String cls) {
        for (String prefix : SAFE_PREFIXES) {
            if (cls.startsWith(prefix)) return true;
        }
        return false;
    }

    private byte[] drain(InputStream in) throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        byte[] tmp = new byte[4096];
        int n;
        while ((n = in.read(tmp)) != -1) buf.write(tmp, 0, n);
        return buf.toByteArray();
    }

    @Override
    public void destroy() {}

    private static class RereadableRequest extends HttpServletRequestWrapper {
        private final byte[] body;
        RereadableRequest(HttpServletRequest req, byte[] body) { super(req); this.body = body; }

        @Override
        public ServletInputStream getInputStream() {
            return new ServletInputStream() {
                private final ByteArrayInputStream bais = new ByteArrayInputStream(body);
                @Override public int read() { return bais.read(); }
                @Override public boolean isFinished() { return bais.available() == 0; }
                @Override public boolean isReady() { return true; }
                @Override public void setReadListener(ReadListener l) {}
            };
        }

        @Override
        public BufferedReader getReader() {
            return new BufferedReader(new InputStreamReader(getInputStream()));
        }
    }
}
