package com.hoopr.auth;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;
import org.springframework.test.web.client.MockRestServiceServer;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;
import static org.junit.jupiter.api.Assertions.*;
import org.springframework.http.MediaType;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.nio.charset.StandardCharsets;
class PasswordSafetyTest {
 String hash(String value)throws Exception{return HexFormat.of().withUpperCase().formatHex(MessageDigest.getInstance("SHA-1").digest(value.getBytes(StandardCharsets.UTF_8)));}
 @Test void rangeLookupUsesOnlyPrefixAndRejectsKnownBreachedPassword()throws Exception{
  String password="very-long-test-password",hash=hash(password);var builder=RestClient.builder();var server=MockRestServiceServer.bindTo(builder).build();
  server.expect(requestTo("/range/"+hash.substring(0,5))).andExpect(header("Add-Padding","true")).andRespond(withSuccess(hash.substring(5)+":10\r\n"+"A".repeat(35)+":0",MediaType.TEXT_PLAIN));
  assertEquals(400,assertThrows(AuthFailure.class,()->new PasswordSafety(builder.build()).validateNewPassword(password)).status);server.verify();
 }
 @Test void zeroCountPaddingDoesNotRejectASafePassword()throws Exception{
  String password="long-unlisted-test-password",hash=hash(password);var builder=RestClient.builder();var server=MockRestServiceServer.bindTo(builder).build();
  server.expect(requestTo("/range/"+hash.substring(0,5))).andRespond(withSuccess(hash.substring(5)+":0",MediaType.TEXT_PLAIN));
  assertDoesNotThrow(()->new PasswordSafety(builder.build()).validateNewPassword(password));server.verify();
 }
 @Test void providerErrorsAndMalformedResponsesFailClosed(){
  for(boolean malformed:new boolean[]{true,false}){var builder=RestClient.builder();var server=MockRestServiceServer.bindTo(builder).build();server.expect(anything()).andRespond(malformed?withSuccess("invalid-response",MediaType.TEXT_PLAIN):withServerError());
   assertEquals(503,assertThrows(AuthFailure.class,()->new PasswordSafety(builder.build()).validateNewPassword("long-unlisted-test-password")).status);server.verify();}
 }
 @Test void shortPasswordsFailBeforeAnyNetworkCall(){assertEquals(400,assertThrows(AuthFailure.class,()->new PasswordSafety(false).validateNewPassword("short-password")).status);}
}
