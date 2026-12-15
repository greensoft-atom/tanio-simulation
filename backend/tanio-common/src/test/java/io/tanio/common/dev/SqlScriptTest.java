package io.tanio.common.dev;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SqlScriptTest {

    @Test
    void splitsAtSemicolonsAndKnowsTheLine() {
        assertThat(SqlScript.split("-- a comment; not a statement\nCREATE TABLE a (\n  id INT -- the id;\n);\n\nINSERT INTO a VALUES (1);"))
                .extracting(s -> s.getLine() + ":" + s.getSql().replaceAll("\\s+", " "))
                .containsExactly("2:CREATE TABLE a ( id INT )", "6:INSERT INTO a VALUES (1)");
    }

    @Test
    void keepsSemicolonsCommentsAndQuotesInsideText() {
        assertThat(SqlScript.split("INSERT INTO a VALUES ('x;y -- z', 'it''s', 'a\\'b;', \"#\");\r\nSELECT 5-1"))
                .extracting(SqlScript.Statement::getSql)
                .containsExactly("INSERT INTO a VALUES ('x;y -- z', 'it''s', 'a\\'b;', \"#\")", "SELECT 5-1");
    }

    @Test
    void countsLinesInsideBlockComments() {
        assertThat(SqlScript.split("/* one;\ntwo */\nSELECT 1;")).containsExactly(new SqlScript.Statement(3, "SELECT 1"));
    }
}
