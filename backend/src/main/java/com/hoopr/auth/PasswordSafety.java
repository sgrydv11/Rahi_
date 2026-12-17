package com.hoopr.auth;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.Duration;
import java.util.*;
import org.springframework.beans.factory.annotation.*;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/** Pwned Passwords range lookup: only five hash characters leave the server. */
@Service
public class PasswordSafety {
 private final RestClient client;private final boolean enabled;
 @Autowired public PasswordSafety(@Value("${hoopr.auth.password-breach-check-enabled:true}") boolean enabled){
  var factory=new SimpleClientHttpRequestFactory(){@Override protected void prepareConnection(java.net.HttpURLConnection connection,String method)throws java.io.IOException{super.prepareConnection(connection,method);connection.setInstanceFollowRedirects(false);}};factory.setConnectTimeout(Duration.ofSeconds(3));factory.setReadTimeout(Duration.ofSeconds(5));
  this.enabled=enabled;client=RestClient.builder().baseUrl("https://api.pwnedpasswords.com").requestFactory(factory).build();
 }
 PasswordSafety(RestClient client){this.client=client;this.enabled=true;}
 public void validateNewPassword(String password){
  AuthService.validatePassword(password);
  if(password.codePointCount(0,password.length())<15)throw new AuthFailure(400,"Use a password of at least 15 characters.");
  if(!enabled)return;
  String digest;
  try{digest=HexFormat.of().withUpperCase().formatHex(MessageDigest.getInstance("SHA-1").digest(password.getBytes(StandardCharsets.UTF_8)));}
  catch(NoSuchAlgorithmException failure){throw unavailable();}
  String response;
  try{response=client.get().uri("/range/"+digest.substring(0,5)).header("Add-Padding","true").header("User-Agent","FlexiRides-PasswordSafety").retrieve().body(String.class);}
  catch(RuntimeException failure){throw unavailable();}
  if(response==null||response.isBlank()||response.length()>1000000)throw unavailable();
  boolean compromised=false;
  for(String line:response.split("\\R")){
   String[] parts=line.strip().split(":",-1);
   if(parts.length!=2||!parts[0].matches("[A-Fa-f0-9]{35}")||!parts[1].matches("[0-9]{1,15}"))throw unavailable();
   if(parts[0].equalsIgnoreCase(digest.substring(5))&&Long.parseLong(parts[1])>0)compromised=true;
  }
  if(compromised)throw new AuthFailure(400,"This password appears in known breaches. Choose a different password.");
 }
 private static AuthFailure unavailable(){return new AuthFailure(503,"Password safety checking is temporarily unavailable. Please try again shortly.");}
}
