package ci.butiki.commerce.subscriptions;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.jdbc.core.RowMapper;

/** Base en mémoire minimale : garde les requêtes reçues et rend les lignes et résultats préparés par le test. */
class FakeJdbc extends JdbcTemplate {

    final List<String> sql = new ArrayList<>();
    final List<List<Object>> arguments = new ArrayList<>();
    List<Map<String, Object>> rows = List.of();
    int updated = 1;
    List<?> list = List.of();
    Object scalar;

    private void record(String statement, Object[] args) {
        sql.add(statement);
        arguments.add(args == null ? List.of() : java.util.Arrays.asList(args));
    }

    @Override
    public <T> List<T> query(String statement, RowMapper<T> mapper, Object... args) {
        record(statement, args);
        List<T> result = new ArrayList<>();
        try {
            for (int i = 0; i < rows.size(); i++) {
                result.add(mapper.mapRow(resultSet(rows.get(i)), i));
            }
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
        return result;
    }

    @Override
    public <T> List<T> query(String statement, RowMapper<T> mapper) {
        return query(statement, mapper, new Object[0]);
    }

    @Override
    public <T> T query(String statement, ResultSetExtractor<T> extractor, Object... args) {
        record(statement, args);
        return null;
    }

    @Override
    public int update(String statement, Object... args) {
        record(statement, args);
        return updated;
    }

    @Override
    public <T> List<T> queryForList(String statement, Class<T> type) {
        return queryForList(statement, type, new Object[0]);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> List<T> queryForList(String statement, Class<T> type, Object... args) {
        record(statement, args);
        return (List<T>) list;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T queryForObject(String statement, Class<T> type, Object... args) {
        record(statement, args);
        return (T) scalar;
    }

    static ResultSet resultSet(Map<String, Object> row) throws SQLException {
        ResultSet rs = mock(ResultSet.class);
        for (var entry : row.entrySet()) {
            String column = entry.getKey();
            Object value = entry.getValue();
            when(rs.getObject(column)).thenReturn(value);
            if (value instanceof UUID) {
                when(rs.getObject(column, UUID.class)).thenReturn((UUID) value);
            }
            if (value instanceof String text) {
                when(rs.getString(column)).thenReturn(text);
            }
            if (value instanceof Number number) {
                when(rs.getLong(column)).thenReturn(number.longValue());
                when(rs.getInt(column)).thenReturn(number.intValue());
            }
            if (value instanceof Boolean flag) {
                when(rs.getBoolean(column)).thenReturn(flag);
            }
            if (value instanceof Timestamp stamp) {
                when(rs.getTimestamp(column)).thenReturn(stamp);
            }
        }
        when(rs.getString(anyString())).thenAnswer(call -> {
            Object v = row.get(call.getArgument(0));
            return v == null ? null : v.toString();
        });
        return rs;
    }
}
