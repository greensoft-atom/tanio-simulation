package io.tanio.common.dev;

import java.util.ArrayList;
import java.util.List;
import lombok.Value;

/** Splits an SQL file into its statements and remembers the line of each, so an error can name the line. */
final class SqlScript {

    @Value
    static class Statement {
        int line;
        String sql;
    }

    private SqlScript() {
    }

    static List<Statement> split(String text) {
        List<Statement> result = new ArrayList<>();
        StringBuilder sql = new StringBuilder();
        int line = 1;
        int startLine = 0;
        int i = 0;
        int n = text.length();
        while (i < n) {
            char c = text.charAt(i);
            int end;
            if (isLineComment(text, i)) {
                end = text.indexOf('\n', i);
                i = end < 0 ? n : end; // keep the line break
                continue;
            } else if (text.startsWith("/*", i)) {
                end = text.indexOf("*/", i + 2);
                end = end < 0 ? n : end + 2;
                line += lineBreaks(text, i, end);
                i = end;
                continue;
            } else if (c == '\'' || c == '"' || c == '`') {
                end = endOfQuote(text, i);
            } else {
                end = i + 1;
            }
            if (c == ';') {
                add(result, startLine, sql);
                startLine = 0;
            } else {
                if (startLine == 0 && !Character.isWhitespace(c)) {
                    startLine = line;
                }
                if (startLine > 0) {
                    sql.append(text, i, end);
                }
            }
            line += lineBreaks(text, i, end);
            i = end;
        }
        add(result, startLine, sql);
        return result;
    }

    private static void add(List<Statement> result, int line, StringBuilder sql) {
        if (sql.toString().trim().length() > 0) {
            result.add(new Statement(line, sql.toString().trim()));
        }
        sql.setLength(0);
    }

    /** MySQL: "#", or "--" followed by a space or the end of the line. */
    private static boolean isLineComment(String text, int i) {
        return text.charAt(i) == '#' || text.startsWith("--", i)
                && (i + 2 == text.length() || Character.isWhitespace(text.charAt(i + 2)));
    }

    private static int endOfQuote(String text, int start) {
        char quote = text.charAt(start);
        int i = start + 1;
        while (i < text.length()) {
            char c = text.charAt(i);
            if (c == '\\' && quote != '`') {
                i++;
            } else if (c == quote) {
                return i + 1; // a doubled quote ('') simply starts the next quoted part
            }
            i++;
        }
        return text.length();
    }

    private static int lineBreaks(String text, int from, int to) {
        int count = 0;
        for (int i = from; i < to; i++) {
            if (text.charAt(i) == '\n') {
                count++;
            }
        }
        return count;
    }
}
