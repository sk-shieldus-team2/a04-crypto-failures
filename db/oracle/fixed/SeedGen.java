import com.team2.Crypto;
import com.team2.Passwords;

import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;

/**
 * 조치본 샘플 데이터(02-seed.sql) 생성기 — 빌드 도구
 *
 * 취약본 01-schema.sql 과 같은 샘플을, 앱과 똑같은 Crypto / Passwords 로 암호화·해시해서
 * INSERT 문으로 만든다. 앱과 같은 클래스를 그대로 쓰므로 형식이 어긋날 일이 없다.
 *
 * 사용법 (레포 루트에서, JDK 8 이상):
 *   set -a; . ./.env; set +a          # CARD_ENC_KEY 를 환경변수로 올림
 *   mkdir -p /tmp/seedgen
 *   javac -encoding UTF-8 -d /tmp/seedgen \
 *     was/fixed/src/main/java/com/team2/Crypto.java \
 *     was/fixed/src/main/java/com/team2/Passwords.java \
 *     db/oracle/fixed/SeedGen.java
 *   java -cp /tmp/seedgen SeedGen db/oracle/fixed/02-seed.sql
 *
 * 생성된 02-seed.sql 은 .gitignore 대상이다. WebLogic 에 넣는 CARD_ENC_KEY 와 같은 키로 만들어야
 * 앱에서 복호화된다. 키를 바꾸면 02-seed.sql 을 다시 만들고 docker compose down -v 후 올린다.
 */
public class SeedGen {

    // {username, password, name, ssn, age, phone, job, income, credit_grade, role}
    private static final String[][] USERS = {
            {"kim",   "kim1234",   "김민수", "900101-1111111", "32", "010-1111-2222", "회사원", "45000000", "2등급", "USER"},
            {"lee",   "lee1234",   "이영호", "880505-1222222", "28", "010-3333-4444", "자영업", "38000000", "3등급", "USER"},
            {"admin", "admin1234", "관리자", "800808-2333333", "40", "010-9999-0000", "관리자", "60000000", "1등급", "ADMIN"},
    };

    // {user_id, account_no, card_no, brand, issued_date, expiry, product_name, card_type}
    private static final String[][] CARDS = {
            {"1", "110-222-333333", "1234-5678-9012-3456", "VISA",   "2024-01-15", "01/29", "더드림 카드", "신용"},
            {"2", "220-333-444444", "2345-6789-0123-4567", "MASTER", "2023-07-10", "07/28", "심플 체크",   "체크"},
    };

    // {card_id, merchant_name, merchant_category, amount, installment}
    private static final String[][] PAYMENTS = {
            {"1", "스타벅스 강남점", "카페",       "5600",  "0"},
            {"1", "쿠팡",           "온라인쇼핑", "89000", "3"},
            {"2", "GS25 역삼점",    "편의점",     "12000", "0"},
    };

    public static void main(String[] args) throws Exception {
        if (args.length != 1) {
            System.err.println("사용법: java -cp <classes> SeedGen <출력 파일>");
            System.exit(2);
        }

        try (PrintWriter out = new PrintWriter(new OutputStreamWriter(
                new FileOutputStream(args[0]), StandardCharsets.UTF_8))) {
            out.println("-- SeedGen 으로 생성됨. 직접 수정하지 말 것. 레포에 올리지 말 것 (.gitignore).");
            out.println("ALTER SESSION SET CONTAINER = XEPDB1;");
            out.println();

            for (String[] u : USERS) {
                out.printf("INSERT INTO team2.users (username, password_hash, name, ssn_enc, age, phone, job, income, credit_grade, role)%n"
                                + "VALUES (%s, %s, %s, %s, %s, %s, %s, %s, %s, %s);%n",
                        q(u[0]), q(Passwords.hash(u[1])), q(u[2]), q(Crypto.encrypt(u[3], "users.ssn")),
                        u[4], q(u[5]), q(u[6]), u[7], q(u[8]), q(u[9]));
            }
            out.println();

            for (String[] c : CARDS) {
                String digits = c[2].replaceAll("[^0-9]", "");
                out.printf("INSERT INTO team2.credit (user_id, account_no_enc, card_no_enc, card_last4, brand, issued_date, expiry, product_name, card_type)%n"
                                + "VALUES (%s, %s, %s, %s, %s, DATE %s, %s, %s, %s);%n",
                        c[0], q(Crypto.encrypt(c[1], "credit.account_no")), q(Crypto.encrypt(c[2], "credit.card_no")),
                        q(digits.substring(digits.length() - 4)), q(c[3]), q(c[4]), q(c[5]), q(c[6]), q(c[7]));
            }
            out.println();

            for (String[] p : PAYMENTS) {
                out.printf("INSERT INTO team2.payment (card_id, merchant_name, merchant_category, amount, installment)%n"
                                + "VALUES (%s, %s, %s, %s, %s);%n",
                        p[0], q(p[1]), q(p[2]), p[3], p[4]);
            }
            out.println();
            out.println("COMMIT;");
        }
        System.err.println("[SeedGen] 생성 완료: " + args[0]);
    }

    /** SQL 문자열 리터럴 (작은따옴표 이스케이프) */
    private static String q(String s) {
        return s == null ? "NULL" : "'" + s.replace("'", "''") + "'";
    }
}
