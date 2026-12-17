package com.hoopr.ride;

import com.hoopr.database.TestDatabase;
import java.util.*;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import static org.junit.jupiter.api.Assertions.*;

class ChatStorageEncryptionIT {
    @Test void legacyBackfillResumesAndRejectsOldWritersWithoutLosingHistory(){
        var source=new DriverManagerDataSource(TestDatabase.required("TEST_DB_URL"),TestDatabase.required("TEST_DB_USERNAME"),TestDatabase.required("TEST_DB_PASSWORD"));
        String schema="chat_cipher_"+UUID.randomUUID().toString().replace("-","");
        new JdbcTemplate(source).execute("CREATE SCHEMA "+schema);source.setSchema(schema);
        var before=Flyway.configure().dataSource(source).schemas(schema).defaultSchema(schema).target("32").load();before.migrate();
        var db=new JdbcTemplate(source);UUID sender=UUID.randomUUID(),client=UUID.randomUUID();
        db.update("INSERT INTO users(id,email,password_hash) VALUES(?,?,?)",sender,sender+"@qa.example.test","fixture-not-a-credential");
        String legacy="Legacy private message नमस्ते";
        long id=db.queryForObject("INSERT INTO chat_messages(sender_id,client_id,body,group_id) VALUES(?,?,?,1) RETURNING id",Long.class,sender,client,legacy);
        Flyway.configure().dataSource(source).schemas(schema).defaultSchema(schema).load().migrate();
        var cipher=new ChatMessageCipher("test","{\"test\":\"AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=\"}");
        ChatStorageEncryption.migrate(source,cipher);
        String encrypted=db.queryForObject("SELECT body FROM chat_messages WHERE id=?",String.class,id);
        assertNotEquals(legacy,encrypted);assertEquals(1,db.queryForObject("SELECT body_encryption_version FROM chat_messages WHERE id=?",Integer.class,id));
        assertEquals(legacy,cipher.decrypt(encrypted,1,new ChatMessageCipher.Context(sender,client,1,null,null)));
        ChatStorageEncryption.migrate(source,cipher);assertEquals(encrypted,db.queryForObject("SELECT body FROM chat_messages WHERE id=?",String.class,id));
        assertThrows(org.springframework.dao.DataAccessException.class,()->db.update("INSERT INTO chat_messages(sender_id,client_id,body,group_id) VALUES(?,?,?,1)",sender,UUID.randomUUID(),"old writer"));
        var wrong=new ChatMessageCipher("other","{\"other\":\"AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=\"}");
        assertThrows(IllegalStateException.class,()->ChatStorageEncryption.migrate(source,wrong));
        byte[] changed=new byte[32];Arrays.fill(changed,(byte)1);
        var wrongMaterial=new ChatMessageCipher("test","{\"test\":\""+Base64.getEncoder().encodeToString(changed)+"\"}");
        assertThrows(IllegalStateException.class,()->ChatStorageEncryption.migrate(source,wrongMaterial));
        assertEquals(encrypted,db.queryForObject("SELECT body FROM chat_messages WHERE id=?",String.class,id));
        // Test schema retained as evidence; no production database or user is touched.
    }
}
