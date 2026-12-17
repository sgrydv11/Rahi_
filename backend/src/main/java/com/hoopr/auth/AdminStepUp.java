package com.hoopr.auth;

import java.time.*;
import java.util.*;
import java.security.*;
import java.nio.charset.StandardCharsets;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** An email code elevates only the requesting, still-active admin session. */
@Service
public class AdminStepUp {
 private final JdbcTemplate db; private final Clock clock; private final OtpMailer mailer; private final byte[] key;
 private final SecureRandom random=new SecureRandom();
 public AdminStepUp(JdbcTemplate db,Clock clock,OtpMailer mailer,AuthSettings settings){this.db=db;this.clock=clock;this.mailer=mailer;key=Base64.getDecoder().decode(settings.jwtSecret());}
 private UUID user(Jwt jwt){return UUID.fromString(jwt.getSubject());}
 private UUID session(Jwt jwt){return UUID.fromString(jwt.getClaimAsString("sid"));}
 private void active(Jwt jwt){
  if(!Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS(SELECT 1 FROM refresh_sessions s JOIN users u ON u.id=s.user_id JOIN admin_memberships a ON a.user_id=u.id WHERE s.id=? AND u.id=? AND u.role='ADMIN' AND u.status='ACTIVE' AND s.primary_method IN ('PASSWORD','GOOGLE') AND NOT s.revoked AND s.expires_at>?)",Boolean.class,session(jwt),user(jwt),clock.instant().atOffset(ZoneOffset.UTC))))throw new AuthFailure(403,"Sign in with password or Google before verifying administrator access.");
 }
 public record Status(boolean verified,long expiresIn){}
 public Status status(Jwt jwt){active(jwt);var until=db.queryForObject("SELECT admin_verified_until FROM refresh_sessions WHERE id=?",java.sql.Timestamp.class,session(jwt));long seconds=until==null?0:Math.max(0,Duration.between(clock.instant(),until.toInstant()).toSeconds());return new Status(seconds>0,seconds);}
 public boolean verified(Jwt jwt){return status(jwt).verified();}
 public record Challenge(UUID challengeId,int expiresIn,int resendAfter){}
 @Transactional public Challenge request(Jwt jwt){
  active(jwt); UUID uid=user(jwt),sid=session(jwt);Instant now=clock.instant();
  db.queryForList("SELECT pg_advisory_xact_lock(hashtext(?))","admin-code:"+uid);
  int recent=db.queryForObject("SELECT count(*) FROM admin_email_challenges WHERE user_id=? AND created_at>?",Integer.class,uid,now.minusSeconds(60).atOffset(ZoneOffset.UTC));
  int hourly=db.queryForObject("SELECT count(*) FROM admin_email_challenges WHERE user_id=? AND created_at>?",Integer.class,uid,now.minusSeconds(3600).atOffset(ZoneOffset.UTC));
  if(recent>0||hourly>=10)throw new AuthFailure(429,"Please wait before requesting another administrator code.");
  UUID id=UUID.randomUUID();String code=String.format(Locale.ROOT,"%06d",random.nextInt(1000000));
  mailer.deliver(db.queryForObject("SELECT email FROM users WHERE id=?",String.class,uid),code);
  db.update("UPDATE admin_email_challenges SET consumed=true WHERE session_id=? AND NOT consumed",sid);
  db.update("INSERT INTO admin_email_challenges(id,session_id,user_id,code_hash,created_at,expires_at) VALUES(?,?,?,?,?,?)",id,sid,uid,hash(id,code),now.atOffset(ZoneOffset.UTC),now.plusSeconds(300).atOffset(ZoneOffset.UTC));
  return new Challenge(id,300,60);
 }
 @Transactional(noRollbackFor=AuthFailure.class) public Status verify(Jwt jwt,UUID id,String code){
  active(jwt);var rows=db.queryForList("SELECT * FROM admin_email_challenges WHERE id=? AND session_id=? AND user_id=? FOR UPDATE",id,session(jwt),user(jwt));
  if(rows.isEmpty())throw invalid();var c=rows.getFirst();
  if((boolean)c.get("consumed")||((Number)c.get("attempts")).intValue()>=5||!((java.sql.Timestamp)c.get("expires_at")).toInstant().isAfter(clock.instant()))throw invalid();
  db.update("UPDATE admin_email_challenges SET attempts=attempts+1 WHERE id=?",id);
  if(code==null||!code.matches("[0-9]{6}")||!MessageDigest.isEqual(hash(id,code).getBytes(StandardCharsets.UTF_8),c.get("code_hash").toString().getBytes(StandardCharsets.UTF_8)))throw invalid();
  db.update("UPDATE admin_email_challenges SET consumed=true WHERE id=?",id);
  db.update("UPDATE refresh_sessions SET admin_verified_until=? WHERE id=? AND NOT revoked",clock.instant().plusSeconds(1800).atOffset(ZoneOffset.UTC),session(jwt));
  return status(jwt);
 }
 private String hash(UUID id,String code){try{var mac=Mac.getInstance("HmacSHA256");mac.init(new SecretKeySpec(key,"HmacSHA256"));return HexFormat.of().formatHex(mac.doFinal(("admin-step-up:"+id+":"+code).getBytes(StandardCharsets.UTF_8)));}catch(GeneralSecurityException e){throw new IllegalStateException("Administrator verification unavailable");}}
 private static AuthFailure invalid(){return new AuthFailure(400,"Invalid or expired administrator code.");}
}
