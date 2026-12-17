package com.hoopr.auth;

import java.time.Clock;
import java.time.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Atomic shared budgets survive restarts and retain no raw IP addresses. */
@Component
public class LoginLimiter {
    private final Clock clock;
    private final JdbcTemplate db;
    private final byte[] key;
    public LoginLimiter(Clock clock,JdbcTemplate db,AuthSettings settings) { this.clock=clock;this.db=db;key=Base64.getDecoder().decode(settings.jwtSecret()); }
    private String hash(String address) {
        try {var mac=Mac.getInstance("HmacSHA256");mac.init(new SecretKeySpec(key,"HmacSHA256"));return HexFormat.of().formatHex(mac.doFinal(("auth-budget:"+address).getBytes(StandardCharsets.UTF_8)));}
        catch(Exception e){throw new IllegalStateException("Authentication budget unavailable");}
    }
    // Reserve an attempt before hashing; only failed or in-flight attempts consume the budget.
    public void succeeded(String address) {
        db.update("UPDATE auth_ip_budgets SET attempts=greatest(0,attempts-1) WHERE address_hash=?",hash(address));
    }
    public void check(String address) {
        Instant now = clock.instant();
        var cutoff=now.minusSeconds(900).atOffset(ZoneOffset.UTC);
        var rows=db.queryForList("""
            INSERT INTO auth_ip_budgets(address_hash,window_start,attempts) VALUES(?,?,1)
            ON CONFLICT(address_hash) DO UPDATE SET
              attempts=CASE WHEN auth_ip_budgets.window_start<=? THEN 1 ELSE auth_ip_budgets.attempts+1 END,
              window_start=CASE WHEN auth_ip_budgets.window_start<=? THEN EXCLUDED.window_start ELSE auth_ip_budgets.window_start END
            WHERE auth_ip_budgets.window_start<=? OR auth_ip_budgets.attempts<20 RETURNING attempts
            """,hash(address),now.atOffset(ZoneOffset.UTC),cutoff,cutoff,cutoff);
        if (rows.isEmpty())
            throw new AuthFailure(429, "Too many login attempts. Try again later.");
        db.update("DELETE FROM auth_ip_budgets WHERE address_hash IN (SELECT address_hash FROM auth_ip_budgets WHERE window_start<? LIMIT 100)",cutoff);
    }
}
