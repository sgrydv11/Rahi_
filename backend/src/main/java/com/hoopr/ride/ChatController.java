package com.hoopr.ride;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

/** One shared room for active members. Ride availability is read live, never copied into messages. */
@RestController @Validated @RequestMapping("/api/v1/chat/messages")
public class ChatController {
    public record Send(@NotNull UUID clientId, @NotBlank @Size(max=1000) String body, UUID rideId, boolean sharePhone, @Positive Long replyToId, @Positive Long groupId) {
        public Send(UUID clientId,String body,UUID rideId) { this(clientId,body,rideId,false,null,null); }
        public Send(UUID clientId,String body,UUID rideId,boolean sharePhone) { this(clientId,body,rideId,sharePhone,null,null); }
        public Send(UUID clientId,String body,UUID rideId,boolean sharePhone,Long replyToId) { this(clientId,body,rideId,sharePhone,replyToId,null); }
    }
    public record Reply(long id, UUID senderId, String senderName, String body,String mobileNumber,boolean mobilePlaceholder) { }
    public record Member(String fullName, String travelPreference, Instant memberSince) { }
    public record Offer(UUID id, String origin, String destination, Instant departureAt, String timeZone,
                        int availableSeats, BigDecimal pricePerSeat, String currency, String status) { }
    public record Message(long id, UUID senderId, String senderName, String body, Instant createdAt, Offer ride,
                          boolean phoneShared, String mobileNumber, boolean mobileVerified, Reply replyTo, Member member, long groupId,boolean mobilePlaceholder) { }
    public record Messages(List<Message> content, long nextCursor, boolean hasMore, long olderCursor, boolean hasOlder) { }
    private final JdbcTemplate jdbc;
    private final ChatMessageCipher cipher;
    public ChatController(JdbcTemplate jdbc,ChatMessageCipher cipher) { this.jdbc = jdbc; this.cipher=cipher; }

    private static final String SELECT = """
        SELECT m.*, p.full_name, p.travel_preference, u.created_at AS member_since,
               parent.id AS parent_id, parent.sender_id AS parent_sender, parent.body AS parent_body, parent.hidden AS parent_hidden, parent.client_id AS parent_client, parent.group_id AS parent_group, parent.body_reply_context AS parent_reply, parent.reply_to_id AS parent_current_reply, parent.ride_id AS parent_ride, parent.body_encryption_version AS parent_version, parent_profile.full_name AS parent_name,coalesce(CASE WHEN parent_user.email LIKE 'demo%@demo.hoopr.test' OR parent_user.email LIKE '%@qa.example.test' THEN right(nullif(btrim(parent_user.mobile_number),''),10) ELSE nullif(btrim(parent_user.mobile_number),'') END,parent_user.chat_display_number) AS parent_mobile,
               ((nullif(btrim(parent_user.mobile_number),'') IS NULL AND parent_user.chat_display_number IS NOT NULL) OR parent_user.email LIKE 'demo%@demo.hoopr.test' OR parent_user.email LIKE '%@qa.example.test') AS parent_placeholder,
               coalesce(CASE WHEN u.email LIKE 'demo%@demo.hoopr.test' OR u.email LIKE '%@qa.example.test' THEN right(nullif(btrim(u.mobile_number),''),10) ELSE nullif(btrim(u.mobile_number),'') END,u.chat_display_number) AS sender_mobile,
               ((nullif(btrim(u.mobile_number),'') IS NULL AND u.chat_display_number IS NOT NULL) OR u.email LIKE 'demo%@demo.hoopr.test' OR u.email LIKE '%@qa.example.test') AS sender_placeholder,
               u.mobile_verified AS sender_mobile_verified,
               r.source_name, r.destination_name, r.departure_at, r.departure_time_zone,
               r.currency, r.price_per_seat, r.status AS ride_status,
               greatest(0,r.available_seats - coalesce((SELECT sum(h.seats) FROM group_seat_holds h
                 WHERE h.ride_id=r.id AND h.status='HELD' AND h.expires_at>CURRENT_TIMESTAMP),0)) AS seats
        FROM chat_messages m JOIN user_profiles p ON p.user_id=m.sender_id JOIN users u ON u.id=m.sender_id LEFT JOIN rides r ON r.id=m.ride_id
        LEFT JOIN chat_messages parent ON parent.id=m.reply_to_id AND parent.group_id=m.group_id AND parent.created_at>=CURRENT_TIMESTAMP-interval '7 days' LEFT JOIN user_profiles parent_profile ON parent_profile.user_id=parent.sender_id LEFT JOIN users parent_user ON parent_user.id=parent.sender_id
        """;

    public Messages list(Jwt jwt,long after) { return list(jwt,after,1,0); }
    @GetMapping @Transactional
    public Messages list(@AuthenticationPrincipal Jwt jwt,@RequestParam(defaultValue="0") @Min(0) long after,
                         @RequestParam(defaultValue="1") @Min(1) long groupId,@RequestParam(defaultValue="0") @Min(0) long before) {
        UUID member=active(jwt); requireGroup(groupId); requireMember(member,groupId);
        var args=new ArrayList<Object>();args.add(groupId);
        String where=" WHERE m.group_id=? AND m.created_at>=CURRENT_TIMESTAMP-interval '7 days'";
        if(after>0){where+=" AND m.id>?";args.add(after);}else if(before>0){where+=" AND m.id<?";args.add(before);}
        boolean ascending=after>0;int limit=ascending?100:50;
        var messages=new ArrayList<>(jdbc.query(SELECT+where+" ORDER BY m.id "+(ascending?"ASC":"DESC")+" LIMIT "+(limit+1),(rs,n)->map(rs),args.toArray()));
        boolean more=messages.size()>limit;if(more)messages.removeLast();if(!ascending)Collections.reverse(messages);
        long oldest=messages.isEmpty()?0:messages.getFirst().id();
        boolean older=oldest>0 && Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM chat_messages WHERE group_id=? AND id<? AND created_at>=CURRENT_TIMESTAMP-interval '7 days')",Boolean.class,groupId,oldest));
        return new Messages(messages,messages.isEmpty()?after:messages.getLast().id(),ascending&&more,oldest,older);
    }
    private void requireMember(UUID member,long group) {
        jdbc.update("INSERT INTO chat_group_preferences(user_id,group_id,last_read_id) VALUES(?,?,coalesce((SELECT max(id) FROM chat_messages WHERE group_id=?),0)) ON CONFLICT DO NOTHING",member,group,group);
        if(Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM chat_group_preferences WHERE user_id=? AND group_id=? AND left_at IS NOT NULL)",Boolean.class,member,group)))throw new RideFailure(403,"Join this group to view or send messages.");
    }
    private void requireGroup(long group) {
        if(!Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM chat_groups WHERE id=?)",Boolean.class,group)))throw new RideFailure(404,"Group not found.");
    }

    @PostMapping
    @Transactional
    public Message send(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Send request) {
        UUID sender = active(jwt);
        long group=request.groupId()==null?1:request.groupId();requireGroup(group); requireMember(sender,group);
        // Serialize sequence assignment with commit order so cursor polling cannot skip an uncommitted message.
        jdbc.queryForList("SELECT pg_advisory_xact_lock(6173052901)");
        var previous = jdbc.query(SELECT + " WHERE m.sender_id=? AND m.client_id=?", (rs,row) -> map(rs), sender,request.clientId());
        String body = request.body().strip();
        if (body.isBlank()) throw new RideFailure(400,"Write a message before sending.");
        if (!previous.isEmpty()) {
            var message = previous.getFirst();
            var stored=jdbc.queryForMap("SELECT body,body_encryption_version,group_id,reply_to_id,ride_id FROM chat_messages WHERE id=?",message.id());
            if (((Number)stored.get("group_id")).longValue()!=group || !Objects.equals(stored.get("reply_to_id"),request.replyToId()) || !Objects.equals(stored.get("ride_id"),request.rideId()) || !cipher.decrypt((String)stored.get("body"),((Number)stored.get("body_encryption_version")).intValue(),new ChatMessageCipher.Context(sender,request.clientId(),group,request.replyToId(),request.rideId())).equals(body))
                throw new RideFailure(409,"This message retry has different content.");
            return message;
        }
        if (jdbc.queryForObject("SELECT count(*) FROM chat_messages WHERE sender_id=? AND created_at>CURRENT_TIMESTAMP-interval '1 minute'", Integer.class,sender)>=20)
            throw new RideFailure(429,"Please slow down. You can send 20 messages per minute.");
        if (request.rideId()!=null) {
            var rides = jdbc.queryForList("SELECT id,lower(source_name) AS source_key,lower(destination_name) AS destination_key FROM rides WHERE id=? AND driver_id=? AND status='SCHEDULED' AND departure_at>CURRENT_TIMESTAMP FOR SHARE",request.rideId(),sender);
            if (rides.isEmpty()) throw new RideFailure(400,"Share one of your own upcoming published rides.");
            if(group!=1 && !Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM chat_groups WHERE id=? AND ((lower(origin)=? AND lower(destination)=?) OR (lower(origin)=? AND lower(destination)=?)))",Boolean.class,group,rides.getFirst().get("source_key"),rides.getFirst().get("destination_key"),rides.getFirst().get("destination_key"),rides.getFirst().get("source_key"))))throw new RideFailure(400,"Share a ride matching this group's route.");
        }
        if(request.replyToId()!=null && !Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM chat_messages WHERE id=? AND group_id=? AND NOT hidden AND created_at>=CURRENT_TIMESTAMP-interval '7 days')",Boolean.class,request.replyToId(),group)))
            throw new RideFailure(400,"The message you are replying to is unavailable.");
        Long id = jdbc.queryForObject("INSERT INTO chat_messages(sender_id,client_id,body,ride_id,share_phone,reply_to_id,group_id,body_reply_context,body_encryption_version) VALUES(?,?,?,?,?,?,?,?,1) RETURNING id",Long.class,sender,request.clientId(),cipher.encrypt(body,new ChatMessageCipher.Context(sender,request.clientId(),group,request.replyToId(),request.rideId())),request.rideId(),true,request.replyToId(),group,request.replyToId());
        return jdbc.queryForObject(SELECT + " WHERE m.id=?",(rs,row)->map(rs),id);
    }
    private UUID active(Jwt jwt) {
        UUID id = UUID.fromString(jwt.getSubject());
        if (!Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM users WHERE id=? AND status='ACTIVE')",Boolean.class,id)))
            throw new RideFailure(403,"Your account is unavailable.");
        return id;
    }
    private Message map(java.sql.ResultSet rs) throws java.sql.SQLException {
        UUID rideId = rs.getBoolean("hidden") ? null : rs.getObject("ride_id",UUID.class);
        Offer ride = rideId==null ? null : new Offer(rideId,rs.getString("source_name"),rs.getString("destination_name"),
            rs.getTimestamp("departure_at").toInstant(),rs.getString("departure_time_zone"),rs.getInt("seats"),
            rs.getBigDecimal("price_per_seat"),rs.getString("currency"),rs.getString("ride_status"));
        return new Message(rs.getLong("id"),rs.getObject("sender_id",UUID.class),rs.getString("full_name"),
            (rs.getBoolean("hidden") ? "Message removed by moderation" : cipher.decrypt(rs.getString("body"),rs.getInt("body_encryption_version"),ChatMessageCipher.storedContext(rs.getObject("sender_id",UUID.class),rs.getObject("client_id",UUID.class),rs.getLong("group_id"),rs.getObject("reply_to_id",Long.class),rs.getObject("body_reply_context",Long.class),rs.getObject("ride_id",UUID.class)))),rs.getTimestamp("created_at").toInstant(),ride,true,rs.getString("sender_mobile"),rs.getBoolean("sender_mobile_verified"),
            rs.getObject("parent_id")==null ? null : new Reply(rs.getLong("parent_id"),rs.getObject("parent_sender",UUID.class),rs.getString("parent_name"),(rs.getBoolean("parent_hidden")?"Message removed by moderation":cipher.decrypt(rs.getString("parent_body"),rs.getInt("parent_version"),ChatMessageCipher.storedContext(rs.getObject("parent_sender",UUID.class),rs.getObject("parent_client",UUID.class),rs.getLong("parent_group"),rs.getObject("parent_current_reply",Long.class),rs.getObject("parent_reply",Long.class),rs.getObject("parent_ride",UUID.class)))),rs.getString("parent_mobile"),rs.getBoolean("parent_placeholder")),
            new Member(rs.getString("full_name"),rs.getString("travel_preference"),rs.getTimestamp("member_since").toInstant()),rs.getLong("group_id"),rs.getBoolean("sender_placeholder"));
    }
}
