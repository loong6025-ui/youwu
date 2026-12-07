package com.example.youwu.data;

import com.example.youwu.data.event.EventEnvelope;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * ClickHouse 客户端。
 *
 * 读：JDBC + JdbcTemplate（简单查询方便）
 * 写：ClickHouse HTTP 接口 + JSONEachRow
 *
 * 为什么写不用 JDBC：
 *   clickhouse-jdbc 0.9.0 的 SQL 解析器对 prepared INSERT 有 ANTLR NPE，
 *   实测 UPDATE 语句换成无库名前缀、received_at 参数化仍然失败。
 *   HTTP 接口是 ClickHouse 的原生写入方式，稳定且不依赖驱动解析器。
 */
public class ClickHouseClient {

    private static final DateTimeFormatter CH_TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS");

    private final JdbcTemplate jdbcTemplate;
    private final NamedParameterJdbcTemplate namedJdbcTemplate;
    private final String httpUrl;
    private final String username;
    private final String password;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3))
            .build();

    public ClickHouseClient(JdbcTemplate jdbcTemplate, String httpUrl, String username, String password) {
        this.jdbcTemplate = jdbcTemplate;
        this.namedJdbcTemplate = new NamedParameterJdbcTemplate(jdbcTemplate);
        this.httpUrl = httpUrl;
        this.username = username;
        this.password = password;
    }

    public List<Map<String, Object>> queryForList(String sql, Object... args) {
        return jdbcTemplate.queryForList(sql, args);
    }

    /** 预定义模板使用 :start / :end 命名参数，避免字符串拼接 */
    public List<Map<String, Object>> queryForList(String sql, Map<String, ?> params) {
        return namedJdbcTemplate.queryForList(sql, params);
    }

    public <T> List<T> query(String sql, RowMapper<T> rowMapper, Object... args) {
        return jdbcTemplate.query(sql, rowMapper, args);
    }

    /**
     * 写入一条事件。
     *
     * HTTP 接口：POST /?query=INSERT INTO ... FORMAT JSONEachRow
     * Basic Auth 使用应用配置里的 ClickHouse 账号。
     */
    public void insertEvent(EventEnvelope event) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("event_id", event.eventId());
        row.put("event_type", empty(event.eventType()));
        row.put("user_id", event.userId() == null ? 0L : event.userId());
        row.put("session_id", empty(event.sessionId()));
        row.put("entity_type", empty(event.entityType()));
        row.put("entity_id", event.entityId() == null ? 0L : event.entityId());
        row.put("occurred_at", formatTime(event.occurredAt()));
        row.put("received_at", LocalDateTime.now().format(CH_TIME));
        row.put("amount", event.amount() == null ? BigDecimal.ZERO : event.amount());
        row.put("props", EventEnvelope.propsToJson(event.props()));
        row.put("trace_id", empty(event.traceId()));

        String query = URLEncoder.encode(
                        "INSERT INTO youwu.events FORMAT JSONEachRow", StandardCharsets.UTF_8)
                .replace("+", "%20");

        String auth = Base64.getEncoder().encodeToString(
                (username + ":" + password).getBytes(StandardCharsets.UTF_8));

        HttpRequest request = HttpRequest.newBuilder(URI.create(httpUrl + "/?query=" + query))
                .timeout(Duration.ofSeconds(5))
                .header("Content-Type", "application/json")
                .header("Authorization", "Basic " + auth)
                .POST(HttpRequest.BodyPublishers.ofString(
                        EventEnvelope.toJson(row), StandardCharsets.UTF_8))
                .build();

        try {
            HttpResponse<String> response = httpClient.send(
                    request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IllegalStateException("ClickHouse 写入失败: HTTP "
                        + response.statusCode() + " " + response.body());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("ClickHouse 写入被中断", e);
        } catch (IOException e) {
            throw new IllegalStateException("ClickHouse 写入失败", e);
        }
    }

    private String formatTime(String value) {
        if (value == null || value.isBlank()) {
            return LocalDateTime.now().format(CH_TIME);
        }
        try {
            return LocalDateTime.parse(value, DateTimeFormatter.ISO_LOCAL_DATE_TIME).format(CH_TIME);
        } catch (Exception ignored) {
            try {
                return OffsetDateTime.parse(value, DateTimeFormatter.ISO_OFFSET_DATE_TIME)
                        .toLocalDateTime().format(CH_TIME);
            } catch (Exception e) {
                return LocalDateTime.now().format(CH_TIME);
            }
        }
    }

    private String empty(String value) {
        return value == null ? "" : value;
    }
}
