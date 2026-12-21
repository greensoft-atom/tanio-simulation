package io.tanio.common.dev;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/** Compares the structure of two databases: tables, columns, indexes, foreign keys and checks. The column order doesn't matter. */
final class SchemaCheck {

    /** Each query returns: table, what, description. */
    private static final String[] QUERIES = {
        "SELECT table_name, '', CONCAT('table, ', table_collation) FROM information_schema.tables WHERE table_schema = ?",
        "SELECT table_name, CONCAT('.', column_name), CONCAT(column_type, IF(is_nullable = 'NO', ' NOT NULL', ' NULL'),"
                + " IF(column_default IS NULL, '', CONCAT(' DEFAULT ', column_default)), IF(extra = '', '', CONCAT(' ', extra)),"
                + " IF(collation_name IS NULL, '', CONCAT(' COLLATE ', collation_name)))"
                + " FROM information_schema.columns WHERE table_schema = ?",
        "SELECT table_name, CONCAT(' index ', index_name), CONCAT(IF(non_unique = 0, 'UNIQUE ', ''), '(',"
                + " GROUP_CONCAT(column_name, IF(sub_part IS NULL, '', CONCAT('(', sub_part, ')')), IF(collation = 'D', ' DESC', '')"
                + " ORDER BY seq_in_index SEPARATOR ', '), ')')"
                + " FROM information_schema.statistics WHERE table_schema = ? GROUP BY table_name, index_name, non_unique",
        "SELECT k.table_name, CONCAT(' foreign key ', k.constraint_name), CONCAT('(', GROUP_CONCAT(k.column_name ORDER BY k.ordinal_position"
                + " SEPARATOR ', '), ') -> ', k.referenced_table_name, '(', GROUP_CONCAT(k.referenced_column_name ORDER BY k.ordinal_position"
                + " SEPARATOR ', '), ') ON DELETE ', r.delete_rule, ' ON UPDATE ', r.update_rule)"
                + " FROM information_schema.key_column_usage k JOIN information_schema.referential_constraints r"
                + " ON r.constraint_schema = k.constraint_schema AND r.constraint_name = k.constraint_name"
                + " WHERE k.table_schema = ? AND k.referenced_table_name IS NOT NULL"
                + " GROUP BY k.table_name, k.constraint_name, k.referenced_table_name, r.delete_rule, r.update_rule",
        "SELECT t.table_name, CONCAT(' check ', t.constraint_name), c.check_clause FROM information_schema.table_constraints t"
                + " JOIN information_schema.check_constraints c"
                + " ON c.constraint_schema = t.constraint_schema AND c.constraint_name = t.constraint_name"
                + " WHERE t.table_schema = ? AND t.constraint_type = 'CHECK'"
    };

    private SchemaCheck() {
    }

    /** Name (for example "player.level" or "player index PRIMARY") → description. */
    static Map<String, String> read(Connection db, String schema) throws SQLException {
        Map<String, String> result = new TreeMap<>();
        for (String sql : QUERIES) {
            try (PreparedStatement query = db.prepareStatement(sql)) {
                query.setString(1, schema);
                try (ResultSet rs = query.executeQuery()) {
                    while (rs.next()) {
                        result.put(rs.getString(1) + rs.getString(2), rs.getString(3));
                    }
                }
            }
        }
        return result;
    }

    /** One line per difference, in the words of somebody who wants to repair the database. */
    static List<String> differences(Map<String, String> schemaSql, Map<String, String> database) {
        List<String> result = new ArrayList<>();
        TreeSet<String> names = new TreeSet<>(schemaSql.keySet());
        names.addAll(database.keySet());
        for (String name : names) {
            String wanted = schemaSql.get(name);
            String found = database.get(name);
            String table = name.split("[. ]", 2)[0];
            boolean wholeTable = !name.equals(table) && (!schemaSql.containsKey(table) || !database.containsKey(table));
            if (wholeTable || wanted != null && wanted.equals(found)) {
                continue; // equal, or the line about the table says it already
            }
            if (found == null) {
                result.add(name + ": missing in the database. schema.sql has: " + wanted);
            } else if (wanted == null) {
                result.add(name + ": only in the database, not in schema.sql: " + found);
            } else {
                result.add(name + ": different\n      schema.sql: " + wanted + "\n      database:   " + found);
            }
        }
        return result;
    }
}
