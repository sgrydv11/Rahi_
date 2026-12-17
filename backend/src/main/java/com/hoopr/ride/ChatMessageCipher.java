package com.hoopr.ride;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.*;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Server-side encryption at rest. Operators holding the key can decrypt; not E2EE. */
@Service
public final class ChatMessageCipher {
    public record Context(UUID sender, UUID client, long group, Long reply, UUID ride) {
        public Context {
            Objects.requireNonNull(sender); Objects.requireNonNull(client);
            if(group<1)throw new IllegalArgumentException("Invalid chat context");
        }
        byte[] aad(String keyId) {
            return ("chat:v1|"+keyId+"|"+sender+"|"+client+"|"+group+"|"+
                    (reply==null?"-":reply)+"|"+(ride==null?"-":ride)).getBytes(StandardCharsets.UTF_8);
        }
    }
    private final Map<String,SecretKeySpec> keys;
    private final String active;
    private final SecureRandom random=new SecureRandom();
    private static final Base64.Encoder ENCODE=Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder DECODE=Base64.getUrlDecoder();

    public static Context storedContext(UUID sender,UUID client,long group,Long currentReply,Long protectedReply,UUID ride) {
        if(currentReply!=null&&!currentReply.equals(protectedReply))throw new IllegalStateException("Chat reply context cannot be authenticated.");
        return new Context(sender,client,group,protectedReply,ride);
    }

    public ChatMessageCipher(@Value("${hoopr.chat.encryption.active-key-id:}") String active,
            @Value("${hoopr.chat.encryption.keys:}") String encodedKeys) {
        try {
            Map<String,String> values=new ObjectMapper().readValue(encodedKeys,new TypeReference<>(){});
            if(values.isEmpty()||values.size()>32)throw new IllegalArgumentException();
            var parsed=new HashMap<String,SecretKeySpec>();
            for(var entry:values.entrySet()) {
                if(!entry.getKey().matches("[A-Za-z0-9_-]{1,32}"))throw new IllegalArgumentException();
                byte[] key=Base64.getDecoder().decode(entry.getValue());
                if(key.length!=32)throw new IllegalArgumentException();
                parsed.put(entry.getKey(),new SecretKeySpec(key,"AES")); Arrays.fill(key,(byte)0);
            }
            if(!parsed.containsKey(active))throw new IllegalArgumentException();
            this.active=active;this.keys=Map.copyOf(parsed);
        }catch(Exception invalid){throw new IllegalArgumentException("Configure CHAT_ENCRYPTION_ACTIVE_KEY_ID and CHAT_ENCRYPTION_KEYS with a matching 32-byte Base64 key; values redacted.");}
    }
    @Override public String toString(){return "ChatMessageCipher[keys redacted]";}
    public void requireKey(String id) {
        if(!keys.containsKey(id))throw new IllegalStateException("A stored chat encryption key is unavailable; restore the configured key ring.");
    }
    public String encrypt(String plaintext,Context context) {
        byte[] clear=plaintext.getBytes(StandardCharsets.UTF_8);
        if(clear.length==0||clear.length>4000)throw new IllegalArgumentException("Invalid chat content length");
        try {
            byte[] nonce=new byte[12];random.nextBytes(nonce);
            Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE,keys.get(active),new GCMParameterSpec(128,nonce));
            cipher.updateAAD(context.aad(active));
            return "enc:v1:"+active+":"+ENCODE.encodeToString(nonce)+":"+ENCODE.encodeToString(cipher.doFinal(clear));
        }catch(GeneralSecurityException failure){throw new IllegalStateException("Chat encryption failed",failure);}
        finally{Arrays.fill(clear,(byte)0);}
    }
    public String decrypt(String stored,int version,Context context) {
        try {
            if(version!=1||stored==null||stored.length()>6000)throw new IllegalArgumentException();
            String[] parts=stored.split(":",-1);
            if(parts.length!=5||!parts[0].equals("enc")||!parts[1].equals("v1"))throw new IllegalArgumentException();
            requireKey(parts[2]);
            byte[] nonce=decode(parts[3]),encrypted=decode(parts[4]);
            if(nonce.length!=12||encrypted.length<17||encrypted.length>4016)throw new IllegalArgumentException();
            Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE,keys.get(parts[2]),new GCMParameterSpec(128,nonce));
            cipher.updateAAD(context.aad(parts[2]));
            byte[] clear=cipher.doFinal(encrypted);
            try{return new String(clear,StandardCharsets.UTF_8);}finally{Arrays.fill(clear,(byte)0);}
        }catch(GeneralSecurityException|RuntimeException failure){throw new IllegalStateException("Chat content cannot be authenticated or decrypted.");}
    }
    private static byte[] decode(String value){
        byte[] bytes=DECODE.decode(value);
        if(!ENCODE.encodeToString(bytes).equals(value))throw new IllegalArgumentException();
        return bytes;
    }
}
