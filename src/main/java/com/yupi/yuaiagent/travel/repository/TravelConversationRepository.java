package com.yupi.yuaiagent.travel.repository;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yupi.yuaiagent.travel.model.PlanningStage;
import com.yupi.yuaiagent.travel.model.RequirementResult;
import com.yupi.yuaiagent.travel.model.TravelConversation;
import com.yupi.yuaiagent.travel.model.TravelRequirement;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class TravelConversationRepository {

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public TravelConversationRepository(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    public TravelConversation getOrCreate(String chatId) {
        UUID id = UUID.fromString(chatId);
        jdbcTemplate.update("""
                INSERT INTO travel_conversation(id, stage)
                VALUES (?, ?)
                ON CONFLICT (id) DO NOTHING
                """, id, PlanningStage.COLLECTING.name());
        return find(chatId).orElseThrow();
    }

    public Optional<TravelConversation> find(String chatId) {
        UUID id = UUID.fromString(chatId);
        List<TravelConversation> rows = jdbcTemplate.query("""
                SELECT id, stage, requirement, last_result, created_at, updated_at
                FROM travel_conversation WHERE id = ?
                """, this::mapRow, id);
        return rows.stream().findFirst();
    }

    public void update(String chatId, PlanningStage stage, TravelRequirement requirement,
                       RequirementResult lastResult) {
        jdbcTemplate.update("""
                UPDATE travel_conversation
                SET stage = ?, requirement = CAST(? AS jsonb), last_result = CAST(? AS jsonb),
                    updated_at = CURRENT_TIMESTAMP
                WHERE id = ?
                """, stage.name(), toJson(requirement), toJson(lastResult), UUID.fromString(chatId));
    }

    public void updateStage(String chatId, PlanningStage stage) {
        jdbcTemplate.update("""
                UPDATE travel_conversation SET stage = ?, updated_at = CURRENT_TIMESTAMP WHERE id = ?
                """, stage.name(), UUID.fromString(chatId));
    }

    public void recoverInterruptedPlanning() {
        jdbcTemplate.update("""
                WITH interrupted AS (
                    UPDATE travel_conversation
                    SET stage = ?, updated_at = CURRENT_TIMESTAMP
                    WHERE stage = ?
                    RETURNING id
                )
                INSERT INTO travel_message(conversation_id, role, message_type, content)
                SELECT id, 'ASSISTANT', 'ERROR', '上次旅行规划因服务重启而中断，请重新确认后发起规划。'
                FROM interrupted
                """, PlanningStage.ERROR.name(), PlanningStage.PLANNING.name());
    }

    public void delete(String chatId) {
        jdbcTemplate.update("DELETE FROM travel_conversation WHERE id = ?", UUID.fromString(chatId));
    }

    public void deleteAll() {
        jdbcTemplate.update("DELETE FROM travel_conversation");
    }

    private TravelConversation mapRow(ResultSet rs, int rowNum) throws SQLException {
        return new TravelConversation(
                rs.getObject("id", UUID.class).toString(),
                PlanningStage.valueOf(rs.getString("stage")),
                fromJson(rs.getString("requirement"), TravelRequirement.class),
                fromJson(rs.getString("last_result"), RequirementResult.class),
                rs.getObject("created_at", OffsetDateTime.class),
                rs.getObject("updated_at", OffsetDateTime.class));
    }

    private String toJson(Object value) {
        if (value == null) return null;
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("无法序列化旅行会话", e);
        }
    }

    private <T> T fromJson(String value, Class<T> type) {
        if (value == null) return null;
        try {
            return objectMapper.readValue(value, type);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("无法读取旅行会话", e);
        }
    }
}
