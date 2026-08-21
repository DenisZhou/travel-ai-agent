package com.yupi.yuaiagent.travel.repository;

import com.yupi.yuaiagent.travel.model.ConversationTurn;
import com.yupi.yuaiagent.travel.model.TravelMessage;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

@Repository
public class TravelMessageRepository {

    private final JdbcTemplate jdbcTemplate;

    public TravelMessageRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public TravelMessage add(String chatId, String role, String type, String content) {
        return jdbcTemplate.queryForObject("""
                INSERT INTO travel_message(conversation_id, role, message_type, content)
                VALUES (?, ?, ?, ?)
                RETURNING id, conversation_id, role, message_type, content, created_at
                """, this::mapRow, UUID.fromString(chatId), role, type, content);
    }

    public List<TravelMessage> findAll(String chatId) {
        return jdbcTemplate.query("""
                SELECT id, conversation_id, role, message_type, content, created_at
                FROM travel_message WHERE conversation_id = ? ORDER BY id
                """, this::mapRow, UUID.fromString(chatId));
    }

    public List<ConversationTurn> findRecentTurns(String chatId, int limit) {
        List<ConversationTurn> turns = new ArrayList<>(jdbcTemplate.query("""
                SELECT role, content FROM travel_message
                WHERE conversation_id = ? AND message_type IN ('USER', 'QUESTION', 'CONFIRMATION')
                ORDER BY id DESC LIMIT ?
                """, (rs, rowNum) -> new ConversationTurn(
                        "USER".equals(rs.getString("role")) ? "用户" : "旅迹AI",
                        rs.getString("content")), UUID.fromString(chatId), limit));
        Collections.reverse(turns);
        return turns;
    }

    private TravelMessage mapRow(ResultSet rs, int rowNum) throws SQLException {
        return new TravelMessage(
                rs.getLong("id"),
                rs.getObject("conversation_id", UUID.class).toString(),
                rs.getString("role"),
                rs.getString("message_type"),
                rs.getString("content"),
                rs.getObject("created_at", OffsetDateTime.class));
    }
}
