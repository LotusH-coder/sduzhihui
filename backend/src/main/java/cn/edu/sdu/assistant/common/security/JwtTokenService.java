package cn.edu.sdu.assistant.common.security;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Date;

@Service
public class JwtTokenService {
    private final SecretKey key; private final long expireHours;
    public JwtTokenService(@Value("${app.security.jwt-secret}") String secret, @Value("${app.security.jwt-expire-hours:24}") long expireHours) {
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8)); this.expireHours = expireHours;
    }
    /** 生成访问令牌，声明中携带角色，供拦截器与权限校验使用 */
    public String create(Long userId, String studentNo, String role) {
        Date now = new Date(); Date expiry = new Date(now.getTime() + Duration.ofHours(expireHours).toMillis());
        return Jwts.builder().subject(userId.toString())
                .claim("studentNo", studentNo).claim("role", role == null ? "STUDENT" : role)
                .issuedAt(now).expiration(expiry).signWith(key).compact();
    }
    /** 解析令牌：返回用户ID与角色；旧令牌无角色声明时按学生处理 */
    public TokenPayload parse(String token) {
        try {
            var claims = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
            Long userId = Long.valueOf(claims.getSubject());
            Object role = claims.get("role");
            return new TokenPayload(userId, role == null ? "STUDENT" : role.toString());
        }
        catch (Exception e) { throw new UnauthorizedException("登录状态已失效，请重新登录"); }
    }
    public long expiresInSeconds() { return Duration.ofHours(expireHours).toSeconds(); }

    /** 访问令牌解析结果 */
    public record TokenPayload(Long userId, String role) {}
}
