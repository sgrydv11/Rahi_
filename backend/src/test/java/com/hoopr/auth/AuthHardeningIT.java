package com.hoopr.auth;

import com.hoopr.database.TestDatabase;
import com.hoopr.user.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.context.*;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={"hoopr.auth.jwt-secret=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=","hoopr.auth.issuer=hoopr-test","hoopr.auth.origins=http://localhost:5173","hoopr.auth.cookie-secure=true","hoopr.auth.cookie-same-site=Lax","hoopr.auth.refresh-lifetime=30d"})
@AutoConfigureMockMvc @Transactional
class AuthHardeningIT {
 @DynamicPropertySource static void database(DynamicPropertyRegistry r){r.add("spring.datasource.url",()->TestDatabase.required("TEST_DB_URL"));r.add("spring.datasource.username",()->TestDatabase.required("TEST_DB_USERNAME"));r.add("spring.datasource.password",()->TestDatabase.required("TEST_DB_PASSWORD"));}
 @Autowired AuthService auth;@Autowired AdminStepUp stepUp;@Autowired JwtDecoder decoder;@Autowired JdbcTemplate db;@Autowired MockMvc mvc;@Autowired AuthSettings settings;@Autowired UserRepository users;@Autowired EmailOtpService otp;
 @MockitoBean OtpMailer mailer;
 String email;UUID id;Jwt jwt;AtomicReference<String> code;
 @BeforeEach void setup(){email="hardening-"+UUID.randomUUID()+"@example.test";id=auth.register(email,"test-password-long","QA User").id();db.update("UPDATE users SET role='ADMIN' WHERE id=?",id);db.update("INSERT INTO admin_memberships(user_id,staff_role) VALUES(?,'OWNER')",id);users.flush();users.findById(id).ifPresent(u->u.role="ADMIN");jwt=decoder.decode(auth.login(email,"test-password-long").access.accessToken());code=new AtomicReference<>();doAnswer(a->{code.set(a.getArgument(1));return null;}).when(mailer).deliver(eq(email),anyString());}
 @Test void adminApiRequiresSessionBoundVerificationAndRejectsCodeReplay() throws Exception {
  mvc.perform(get("/api/v1/admin/access").header("Authorization","Bearer "+jwt.getTokenValue())).andExpect(status().isForbidden());
  var challenge=stepUp.request(jwt);String original=code.get();assertFalse(stepUp.status(jwt).verified());
  Jwt other=decoder.decode(auth.login(email,"test-password-long").access.accessToken());
  assertThrows(AuthFailure.class,()->stepUp.verify(other,challenge.challengeId(),original));
  assertTrue(stepUp.verify(jwt,challenge.challengeId(),original).verified());
  assertFalse(stepUp.status(other).verified());
  assertThrows(AuthFailure.class,()->stepUp.verify(jwt,challenge.challengeId(),original));
  mvc.perform(get("/api/v1/admin/access").header("Authorization","Bearer "+jwt.getTokenValue())).andExpect(status().isOk());
  db.update("UPDATE refresh_sessions SET admin_verified_until=now()-interval '1 second' WHERE id=?",UUID.fromString(jwt.getClaimAsString("sid")));
  mvc.perform(get("/api/v1/admin/access").header("Authorization","Bearer "+jwt.getTokenValue())).andExpect(status().isForbidden());
 }
 @Test void adminCodesAreHashedLimitedExpiringAndUnavailableWithoutEmailDelivery(){
  var challenge=stepUp.request(jwt);assertNotEquals(code.get(),db.queryForObject("SELECT code_hash FROM admin_email_challenges WHERE id=?",String.class,challenge.challengeId()));
  assertThrows(AuthFailure.class,()->stepUp.request(jwt));
  for(int i=0;i<5;i++)assertThrows(AuthFailure.class,()->stepUp.verify(jwt,challenge.challengeId(),"invalid"));
  assertThrows(AuthFailure.class,()->stepUp.verify(jwt,challenge.challengeId(),code.get()));
  db.update("UPDATE admin_email_challenges SET attempts=0,expires_at=now()-interval '1 second' WHERE id=?",challenge.challengeId());
  assertThrows(AuthFailure.class,()->stepUp.verify(jwt,challenge.challengeId(),code.get()));
 }
 @Test void emailOtpAloneCannotBeRepeatedToClaimASecondFactor(){
  var user=users.findById(id).orElseThrow();Jwt otpSession=decoder.decode(auth.newSession(user,"EMAIL_OTP").access.accessToken());
  assertThrows(AuthFailure.class,()->stepUp.request(otpSession));
 }
 @Test void legacySignupStaysClosedWhenDeliveryIsDisabled(){when(mailer.enabled()).thenReturn(false);assertEquals(409,assertThrows(AuthFailure.class,()->otp.requireLegacyRegistrationAllowed()).status);}
 @Test void ipBudgetIsSharedAcrossLimiterInstancesExpiresAndStoresNoRawAddress(){
  Instant now=Instant.now();String address="qa-"+UUID.randomUUID();var a=new LoginLimiter(Clock.fixed(now,ZoneOffset.UTC),db,settings);var b=new LoginLimiter(Clock.fixed(now,ZoneOffset.UTC),db,settings);
  for(int i=0;i<20;i++)(i%2==0?a:b).check(address);
  assertThrows(AuthFailure.class,()->b.check(address));a.succeeded(address);b.check(address);assertThrows(AuthFailure.class,()->a.check(address));
  new LoginLimiter(Clock.fixed(now.plusSeconds(901),ZoneOffset.UTC),db,settings).check(address);
  assertEquals(0,db.queryForObject("SELECT count(*) FROM auth_ip_budgets WHERE address_hash=?",Integer.class,address));
 }
}
