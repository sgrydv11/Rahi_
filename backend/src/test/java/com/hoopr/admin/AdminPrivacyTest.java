package com.hoopr.admin;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import java.util.Map;
class AdminPrivacyTest {
 @Test void emailMaskingNeverReturnsTheAddressOrMalformedData(){assertEquals("a***@e***",AdminPrivacy.email("alice@example.test"));assertEquals("Hidden",AdminPrivacy.email(null));assertEquals("Hidden",AdminPrivacy.email("invalid"));}
 @Test void operationalIdentifiersRemainButEmailFieldsAreMasked(){var original=Map.<String,Object>of("id","record-id","email","alice@example.test");var masked=AdminPrivacy.record(original);assertEquals("record-id",masked.get("id"));assertEquals("a***@e***",masked.get("email"));assertEquals("alice@example.test",original.get("email"));}
}
