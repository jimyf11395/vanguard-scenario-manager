package pe.vanguard.scn.proyecciones.comun;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.agroal.api.AgroalDataSource;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.postgresql.util.PGobject;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Acceso a datos con SQL explícito y siempre parametrizado (Lineamiento de BD 2.9 y 2.10).
 * Las consultas devuelven filas como mapas cuyas claves son los alias de columna del SELECT.
 * Participa de la transacción JTA activa (@Transactional).
 */
@ApplicationScoped
public class Db {

    @Inject
    AgroalDataSource ds;

    @Inject
    ObjectMapper mapper;

    /** Envuelve un valor que debe enviarse como jsonb. En el SQL usar CAST(? AS jsonb). */
    public record Json(String valor) {
    }

    public Json json(Object valor) {
        try {
            return new Json(mapper.writeValueAsString(valor));
        } catch (Exception e) {
            throw new IllegalArgumentException("No se pudo serializar a JSON", e);
        }
    }

    public List<Map<String, Object>> filas(String sql, Object... params) {
        try (Connection c = ds.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            asignar(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                ResultSetMetaData md = rs.getMetaData();
                List<Map<String, Object>> out = new ArrayList<>();
                while (rs.next()) {
                    Map<String, Object> fila = new LinkedHashMap<>();
                    for (int i = 1; i <= md.getColumnCount(); i++) {
                        fila.put(md.getColumnLabel(i), convertir(rs.getObject(i)));
                    }
                    out.add(fila);
                }
                return out;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Error de base de datos: " + e.getMessage(), e);
        }
    }

    public Optional<Map<String, Object>> fila(String sql, Object... params) {
        List<Map<String, Object>> l = filas(sql, params);
        return l.isEmpty() ? Optional.empty() : Optional.of(l.get(0));
    }

    public int ejecutar(String sql, Object... params) {
        try (Connection c = ds.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            asignar(ps, params);
            return ps.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Error de base de datos: " + e.getMessage(), e);
        }
    }

    /** Ejecuta la misma sentencia para varias filas en un solo viaje. */
    public void lote(String sql, List<Object[]> filas) {
        if (filas.isEmpty()) {
            return;
        }
        try (Connection c = ds.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            int n = 0;
            for (Object[] p : filas) {
                asignar(ps, p);
                ps.addBatch();
                if (++n % 500 == 0) {
                    ps.executeBatch();
                }
            }
            ps.executeBatch();
        } catch (SQLException e) {
            throw new IllegalStateException("Error de base de datos: " + e.getMessage(), e);
        }
    }

    private void asignar(PreparedStatement ps, Object[] params) throws SQLException {
        for (int i = 0; i < params.length; i++) {
            Object p = params[i];
            if (p instanceof Json j) {
                ps.setString(i + 1, j.valor());
            } else if (p instanceof LocalDate d) {
                ps.setObject(i + 1, d);
            } else {
                ps.setObject(i + 1, p);
            }
        }
    }

    private Object convertir(Object v) {
        if (v instanceof java.sql.Date d) {
            return d.toLocalDate();
        }
        if (v instanceof Timestamp t) {
            return t.toLocalDateTime();
        }
        if (v instanceof PGobject pg && pg.getType() != null && pg.getType().startsWith("json")) {
            try {
                return pg.getValue() == null ? null : mapper.readValue(pg.getValue(), JsonNode.class);
            } catch (Exception e) {
                return pg.getValue();
            }
        }
        return v;
    }
}
