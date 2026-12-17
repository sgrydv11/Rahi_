package com.hoopr.ride;

import java.sql.*;
import java.util.*;
import javax.sql.DataSource;

/** Resumable, bounded legacy backfill using the Flyway/migration datasource. */
public final class ChatStorageEncryption {
    private ChatStorageEncryption(){}
    public static void migrate(DataSource source,ChatMessageCipher cipher) {
        try(Connection db=source.getConnection()) {
            db.setAutoCommit(false);
            try {
                try(var statement=db.createStatement();var rows=statement.executeQuery(
                        "SELECT DISTINCT ON (split_part(body,':',3)) body,sender_id,client_id,group_id,reply_to_id,body_reply_context,ride_id FROM chat_messages WHERE body_encryption_version=1 ORDER BY split_part(body,':',3),id")) {
                    // Verify key material, not just key names, before becoming ready.
                    while(rows.next())cipher.decrypt(rows.getString("body"),1,ChatMessageCipher.storedContext(
                            rows.getObject("sender_id",UUID.class),rows.getObject("client_id",UUID.class),rows.getLong("group_id"),
                            rows.getObject("reply_to_id",Long.class),rows.getObject("body_reply_context",Long.class),rows.getObject("ride_id",UUID.class)));
                }
                db.commit();
                while(true) {
                    var batch=new ArrayList<Row>();
                    try(var statement=db.createStatement();var rows=statement.executeQuery("SELECT id,sender_id,client_id,group_id,body_reply_context,ride_id,body FROM chat_messages WHERE body_encryption_version=0 ORDER BY id LIMIT 100 FOR UPDATE")) {
                        while(rows.next())batch.add(new Row(rows.getLong("id"),rows.getString("body"),new ChatMessageCipher.Context(
                                rows.getObject("sender_id",UUID.class),rows.getObject("client_id",UUID.class),rows.getLong("group_id"),
                                rows.getObject("body_reply_context",Long.class),rows.getObject("ride_id",UUID.class))));
                    }
                    if(batch.isEmpty()){db.commit();return;}
                    try(var update=db.prepareStatement("UPDATE chat_messages SET body=?,body_encryption_version=1 WHERE id=? AND body_encryption_version=0")) {
                        for(var row:batch){update.setString(1,cipher.encrypt(row.body(),row.context()));update.setLong(2,row.id());if(update.executeUpdate()!=1)throw new SQLException("Chat migration conflict");}
                    }
                    db.commit();
                }
            }catch(Exception failure){db.rollback();throw failure;}
        }catch(Exception failure){throw new IllegalStateException("Chat storage encryption migration failed; check key availability and migration access. No plaintext fallback is enabled.",failure);}
    }
    private record Row(long id,String body,ChatMessageCipher.Context context){
        @Override public String toString(){return "ChatMigrationRow[content redacted]";}
    }
}
