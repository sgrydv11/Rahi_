package com.hoopr.auth;

import com.hoopr.database.TestDatabase;
import com.hoopr.ride.*;
import com.hoopr.user.TravelPreference;
import com.fasterxml.jackson.databind.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.*;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.http.MediaType;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={"hoopr.auth.jwt-secret=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=","hoopr.auth.issuer=hoopr-test","hoopr.auth.origins=http://localhost:5173","hoopr.auth.cookie-secure=true"})
@AutoConfigureMockMvc
class GuestCheckoutIT {
 @DynamicPropertySource static void database(DynamicPropertyRegistry r){r.add("spring.datasource.url",()->TestDatabase.required("TEST_DB_URL"));r.add("spring.datasource.username",()->TestDatabase.required("TEST_DB_USERNAME"));r.add("spring.datasource.password",()->TestDatabase.required("TEST_DB_PASSWORD"));}
 @Autowired MockMvc mvc; @Autowired JdbcTemplate jdbc; @Autowired ObjectMapper json;
 @Autowired AuthService auth; @Autowired EmailOtpService otp; @Autowired RideService rides;
 @MockitoBean OtpMailer mailer;
 final Map<String,String> codes=new ConcurrentHashMap<>();
 String email; UUID ownerId;
 @BeforeEach void setup(){ownerId=null;email=UUID.randomUUID()+"@guest.example.test";doAnswer(c->{codes.put(c.getArgument(0),c.getArgument(1));return null;}).when(mailer).deliver(anyString(),anyString());}
 @AfterEach void cleanup(){
  if(ownerId!=null){jdbc.update("DELETE FROM booking_payments WHERE booking_id IN (SELECT b.id FROM bookings b JOIN rides r ON r.id=b.ride_id WHERE r.driver_id=?)",ownerId);jdbc.update("DELETE FROM bookings WHERE ride_id IN (SELECT id FROM rides WHERE driver_id=?)",ownerId);jdbc.update("DELETE FROM rides WHERE driver_id=?",ownerId);}
  var ids=new ArrayList<>(jdbc.queryForList("SELECT id FROM users WHERE email=?",UUID.class,email));if(ownerId!=null)ids.add(ownerId);
  for(var id:ids){jdbc.update("DELETE FROM driver_profiles WHERE user_id=?",id);jdbc.update("DELETE FROM refresh_tokens WHERE session_id IN (SELECT id FROM refresh_sessions WHERE user_id=?)",id);jdbc.update("DELETE FROM refresh_sessions WHERE user_id=?",id);jdbc.update("DELETE FROM user_profiles WHERE user_id=?",id);jdbc.update("DELETE FROM users WHERE id=?",id);}
  for(var address:codes.keySet())jdbc.update("DELETE FROM email_otp_challenges WHERE email=?",address);
 }
 JsonNode postNative(String path,Object body,int status)throws Exception{return json.readTree(mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body))).andExpect(status().is(status)).andReturn().getResponse().getContentAsString());}
 @Test void nativeGuestVerifiesBooksRetriesListsAndCancelsWithoutPassword()throws Exception{
  var owner=auth.register(UUID.randomUUID()+"@driver.example.test","driver-test-password-long","Test Driver",TravelPreference.DRIVER);
  ownerId=owner.id();
  var ride=rides.create(owner.id(),new RideDtos.Create("Indore","Ujjain",null,null,Instant.now().plusSeconds(172800),"Asia/Kolkata",2,new BigDecimal("125.50"),"INR",null,null));
  var body=Map.of("seats",1,"rideVersion",ride.version(),"details",Map.of("boardingPoint","Indore","droppingPoint","Ujjain","demoPaymentMethod","DIRECT","passengers",List.of(Map.of("name","Guest Passenger","age",25,"gender","MALE"))));
  String path="/api/v1/rides/"+ride.id()+"/bookings", key=UUID.randomUUID().toString();
  mvc.perform(post(path).header("Idempotency-Key",key).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body))).andExpect(status().isForbidden());
  var challenge=postNative("/api/v1/mobile/auth/guest/request",Map.of("identifier",email,"acceptedTerms",true,"acceptedPrivacy",true),200);
  assertFalse(challenge.has("code"));assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM users WHERE email=?",Integer.class,email));
  var session=postNative("/api/v1/mobile/auth/otp/verify",Map.of("challengeId",challenge.path("challengeId").asText(),"code",codes.get(email)),200);
  assertEquals("PASSENGER",session.path("user").path("travelPreference").asText());
  String token="Bearer "+session.path("accessToken").asText();
  var response=mvc.perform(post(path).header("Authorization",token).header("Idempotency-Key",key).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body))).andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("CONFIRMED")).andReturn().getResponse();
  UUID booking=UUID.fromString(json.readTree(response.getContentAsString()).path("id").asText());
  mvc.perform(post(path).header("Authorization",token).header("Idempotency-Key",key).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body))).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(booking.toString()));
  assertEquals(1,jdbc.queryForObject("SELECT available_seats FROM rides WHERE id=?",Integer.class,ride.id()));
  assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM booking_payments WHERE booking_id=? AND paid_at IS NOT NULL",Integer.class,booking));
  mvc.perform(get("/api/v1/bookings/"+booking).header("Authorization",token)).andExpect(status().isOk());
  mvc.perform(post("/api/v1/bookings/"+booking+"/cancel").header("Authorization",token).contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Guest test cancellation\"}")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED_BY_PASSENGER"));
  assertEquals(2,jdbc.queryForObject("SELECT available_seats FROM rides WHERE id=?",Integer.class,ride.id()));
  postNative("/api/v1/mobile/auth/otp/verify",Map.of("challengeId",challenge.path("challengeId").asText(),"code",codes.get(email)),401);
 }
 @Test void browserGuestRequiresOriginCsrfConsentAndSetsHttpOnlySession()throws Exception{
  var body=Map.of("identifier",email,"acceptedTerms",true,"acceptedPrivacy",true);
  mvc.perform(post("/api/v1/auth/guest/request").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body))).andExpect(status().isForbidden());
  mvc.perform(post("/api/v1/mobile/auth/guest/request").header("Origin","http://localhost:5173").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body))).andExpect(status().isForbidden());
  var csrfResponse=mvc.perform(get("/api/v1/auth/csrf")).andReturn().getResponse();
  var csrf=json.readTree(csrfResponse.getContentAsString());var cookie=csrfResponse.getCookie("XSRF-TOKEN");
  mvc.perform(post("/api/v1/auth/guest/request").header("Origin","http://localhost:5173").cookie(cookie).header(csrf.path("headerName").asText(),csrf.path("token").asText()).contentType(MediaType.APPLICATION_JSON).content("{\"identifier\":\""+email+"\",\"acceptedTerms\":false,\"acceptedPrivacy\":true}")).andExpect(status().isBadRequest());
  var response=mvc.perform(post("/api/v1/auth/guest/request").header("Origin","http://localhost:5173").cookie(cookie).header(csrf.path("headerName").asText(),csrf.path("token").asText()).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body))).andExpect(status().isOk()).andReturn().getResponse();
  var challenge=json.readTree(response.getContentAsString());
  var verified=mvc.perform(post("/api/v1/auth/otp/verify").header("Origin","http://localhost:5173").cookie(cookie).header(csrf.path("headerName").asText(),csrf.path("token").asText()).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("challengeId",challenge.path("challengeId").asText(),"code",codes.get(email))))).andExpect(status().isOk()).andReturn().getResponse();
  assertTrue(verified.getHeader("Set-Cookie").contains("HttpOnly"));assertFalse(json.readTree(verified.getContentAsString()).has("refreshToken"));
  assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM user_legal_consents WHERE user_id=(SELECT id FROM users WHERE email=?)",Integer.class,email));
 }
 @Test void existingAccountIsReusedAndFailuresStayClosed(){
  var existing=auth.register(email,"existing-password-long","Existing Passenger",TravelPreference.BOTH);
  var challenge=otp.requestGuest(email);
  assertEquals(existing.id(),otp.verify(challenge.challengeId(),codes.get(email)).access.user().id());
  assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM users WHERE email=?",Integer.class,email));
 }
 @Test void guestCodesExpireThrottleAndLockAfterFiveFailures(){
  var c=otp.requestGuest(email);assertEquals(429,assertThrows(AuthFailure.class,()->otp.requestGuest(email)).status);
  String wrong=codes.get(email).equals("000000")?"111111":"000000";
  for(int i=0;i<5;i++)assertThrows(AuthFailure.class,()->otp.verify(c.challengeId(),wrong));
  assertThrows(AuthFailure.class,()->otp.verify(c.challengeId(),codes.get(email)));
  assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM users WHERE email=?",Integer.class,email));
  String second=UUID.randomUUID()+"@guest.example.test";var expires=otp.requestGuest(second);
  jdbc.update("UPDATE email_otp_challenges SET expires_at=now()-interval '1 second' WHERE id=?",expires.challengeId());
  assertThrows(AuthFailure.class,()->otp.verify(expires.challengeId(),codes.get(second)));
 }
}
