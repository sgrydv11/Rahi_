package com.hoopr.ride;

import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ChatMessageCipherTest {
    private static final String KEY="AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=";
    private final ChatMessageCipher cipher=new ChatMessageCipher("test","{\"test\":\""+KEY+"\"}");
    private final ChatMessageCipher.Context context=new ChatMessageCipher.Context(UUID.randomUUID(),UUID.randomUUID(),2L,null,null);
    @Test void roundTripsUnicodeWithoutStoringPlaintext(){
        String text="Private journey नमस्ते 🚗";String stored=cipher.encrypt(text,context);
        assertTrue(stored.startsWith("enc:v1:test:"));assertFalse(stored.contains(text));
        assertEquals(text,cipher.decrypt(stored,1,context));
    }
    @Test void repeatedMessagesUseDifferentNonces(){assertNotEquals(cipher.encrypt("same",context),cipher.encrypt("same",context));}
    @Test void deletedParentPreservesContextButRetargetedQuoteIsRejected(){
        assertEquals(9L,ChatMessageCipher.storedContext(context.sender(),context.client(),2,null,9L,null).reply());
        assertThrows(IllegalStateException.class,()->ChatMessageCipher.storedContext(context.sender(),context.client(),2,10L,9L,null));
    }
    @Test void contextSubstitutionAndTamperingFailClosed(){
        String stored=cipher.encrypt("private",context);
        for(var different:List.of(new ChatMessageCipher.Context(UUID.randomUUID(),context.client(),2,null,null),
                new ChatMessageCipher.Context(context.sender(),UUID.randomUUID(),2,null,null),
                new ChatMessageCipher.Context(context.sender(),context.client(),3,null,null),
                new ChatMessageCipher.Context(context.sender(),context.client(),2,9L,null),
                new ChatMessageCipher.Context(context.sender(),context.client(),2,null,UUID.randomUUID())))
            assertThrows(IllegalStateException.class,()->cipher.decrypt(stored,1,different));
        String[] parts=stored.split(":");byte[] data=Base64.getUrlDecoder().decode(parts[4]);data[0]^=1;
        parts[4]=Base64.getUrlEncoder().withoutPadding().encodeToString(data);
        assertThrows(IllegalStateException.class,()->cipher.decrypt(String.join(":",parts),1,context));
    }
    @Test void malformedLegacyAndUnknownKeysNeverReturnPlaintext(){
        for(String stored:List.of("old plaintext","enc:v1:missing:bad:bad","enc:v1:test:bad:bad"))
            assertThrows(IllegalStateException.class,()->cipher.decrypt(stored,1,context));
        assertThrows(IllegalStateException.class,()->cipher.decrypt("old plaintext",0,context));
    }
    @Test void invalidKeyConfigurationAndWeakKeyLengthFailStartup(){
        for(String values:List.of("","{}","{\"test\":\"YWJj\"}","{\"other\":\""+KEY+"\"}"))
            assertThrows(IllegalArgumentException.class,()->new ChatMessageCipher("test",values));
        assertFalse(cipher.toString().contains(KEY));
    }
    @Test void rotationRetainsOldKeyReadsAndNewKeyWrites(){
        byte[] next=new byte[32];new java.security.SecureRandom().nextBytes(next);
        String second=Base64.getEncoder().encodeToString(next);
        var rotated=new ChatMessageCipher("next","{\"test\":\""+KEY+"\",\"next\":\""+second+"\"}");
        assertEquals("before",rotated.decrypt(cipher.encrypt("before",context),1,context));
        assertTrue(rotated.encrypt("after",context).startsWith("enc:v1:next:"));
        assertThrows(IllegalStateException.class,()->cipher.decrypt(rotated.encrypt("after",context),1,context));
    }
    @Test void largestUnicodeAndSingleCharacterRoundTrip(){
        for(String text:List.of("x","界".repeat(1000)))assertEquals(text,cipher.decrypt(cipher.encrypt(text,context),1,context));
    }
}
