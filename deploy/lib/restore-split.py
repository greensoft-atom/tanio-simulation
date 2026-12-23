#!/usr/bin/env python3
"""Splits a mysqldump file (stdin) for the fast restore of database.md §10, used by "tanio restore".

Writes into the folder given as the only argument:
  position          "<binlog file> <position>" of the dump (--source-data=2)
  tables.sql        databases and tables with only their primary key, and everything else of the dump that isn't data
  data/<db>.<table>.sql   the rows of one table, without checks and without binlog, so 4 can be loaded at the same time
  keys/<db>.<table>.sql   one ALTER TABLE with the other keys of the table, built once after the data
  foreign-keys.sql  the foreign keys, last (without checking the rows again: they came from a database that had them)
  after.sql         triggers and routines, if the dump has some (after the data, so they don't fire during the load)

A line that the mysql client would run as its own command (for example "\\! …" or "system …") stops the split: "tanio restore"
pipes these files into mysql. Not handled, because the databases have none: the session settings that mysqldump writes around a
trigger stay in tables.sql.
"""
import os
import re
import sys

# as the dump itself: NO_AUTO_VALUE_ON_ZERO keeps a row with the id 0 as it is
SESSION = ("SET NAMES utf8mb4;\nSET foreign_key_checks = 0;\nSET unique_checks = 0;\nSET sql_log_bin = 0;\n"
           "SET time_zone = '+00:00';\nSET sql_mode = 'NO_AUTO_VALUE_ON_ZERO';\nSET autocommit = 1;\n")
POSITION = re.compile(r"^-- CHANGE (?:MASTER|REPLICATION SOURCE) TO (?:MASTER|SOURCE)_LOG_FILE='([^']+)', (?:MASTER|SOURCE)_LOG_POS=(\d+);")
USE = re.compile(r"^USE `([^`]+)`;")
CREATE = re.compile(r"^CREATE TABLE `([^`]+)` \($")
INSERT = re.compile(r"^INSERT INTO `([^`]+)` ")
SECONDARY = re.compile(r"^\s*((UNIQUE |FULLTEXT |SPATIAL )?KEY `.*)$")
FOREIGN = re.compile(r"^\s*(CONSTRAINT `[^`]+` FOREIGN KEY .*)$")
SKIP = re.compile(r"^(LOCK TABLES |UNLOCK TABLES;|/\*!40000 ALTER TABLE `[^`]+` (DISABLE|ENABLE) KEYS \*/;)")
SAFE = re.compile(r"^[A-Za-z0-9_$]+$")
CLIENT_COMMAND = re.compile(r"^\s*(\\|(system|source|tee|pager|edit|connect|nopager|notee|charset|delimiter|use|warnings|nowarning|"
                            r"rehash|print|prompt|status|go|ego|exit|quit|help|clear|query_attributes|resetconnection)(\s|;|$))",
                            re.IGNORECASE)
AUTO_COLUMN = re.compile(r"^\s*`([^`]+)` .*\bAUTO_INCREMENT\b")
KEY_FIRST_COLUMN = re.compile(r"KEY `[^`]+` \(`([^`]+)`")


def checked(text):
    """A line for tables.sql or after.sql: never one the mysql client runs itself (USE and DELIMITER only as mysqldump writes them)."""
    if CLIENT_COMMAND.match(text) and not USE.match(text) and not text.startswith("DELIMITER "):
        raise SystemExit("a line that the mysql client would run as a command: " + text[:80].rstrip())
    return text


def main(out):
    os.makedirs(os.path.join(out, "data"))
    os.makedirs(os.path.join(out, "keys"))
    tables = open(os.path.join(out, "tables.sql"), "w", encoding="utf-8")
    tables.write("SET sql_log_bin = 0;\n")
    foreign = open(os.path.join(out, "foreign-keys.sql"), "w", encoding="utf-8")
    after = open(os.path.join(out, "after.sql"), "w", encoding="utf-8")
    foreign.write(SESSION)
    after.write("SET NAMES utf8mb4;\nSET sql_log_bin = 0;\n")
    data = {}
    position = None
    database = None
    create = None  # (table, lines) while inside CREATE TABLE
    in_delimiter = False
    for line in sys.stdin.buffer:
        text = line.decode("utf-8")
        if in_delimiter:
            after.write(checked(text))
            if text.startswith("DELIMITER ;"):
                in_delimiter = False
            continue
        if text.startswith("DELIMITER "):
            if database:
                after.write("USE `%s`;\n" % database)
            after.write(text)
            in_delimiter = True
            continue
        if create is not None:
            table, columns = create
            body = text.rstrip("\n")
            if body.startswith(")"):
                auto = [AUTO_COLUMN.match(c).group(1) for c in columns if AUTO_COLUMN.match(c)]
                # a key that starts with the AUTO_INCREMENT column must be there at CREATE TABLE
                keys = [c for c in columns if SECONDARY.match(c)
                        and not (KEY_FIRST_COLUMN.search(c) and KEY_FIRST_COLUMN.search(c).group(1) in auto)]
                fks = [c for c in columns if FOREIGN.match(c)]
                kept = [c for c in columns if c not in keys and c not in fks]
                tables.write(checked("CREATE TABLE `%s` (\n%s\n%s\n" % (table, ",\n".join(kept), body)))
                if keys:
                    # MySQL builds only one FULLTEXT key per ALTER TABLE
                    normal = [k for k in keys if not k.lstrip().startswith("FULLTEXT ")]
                    groups = ([normal] if normal else []) + [[k] for k in keys if k.lstrip().startswith("FULLTEXT ")]
                    with open(os.path.join(out, "keys", "%s.%s.sql" % (database, table)), "w", encoding="utf-8") as f:
                        f.write(SESSION)
                        for group in groups:
                            f.write("ALTER TABLE `%s`.`%s`\n  %s;\n" % (database, table,
                                    ",\n  ".join("ADD " + SECONDARY.match(k).group(1) for k in group)))
                for fk in fks:
                    foreign.write("ALTER TABLE `%s`.`%s` ADD %s;\n" % (database, table, FOREIGN.match(fk).group(1)))
                create = None
            else:
                columns.append(body.rstrip(","))
            continue
        m = POSITION.match(text)
        if m:
            position = (m.group(1), m.group(2))
            continue
        m = USE.match(text)
        if m:
            database = m.group(1)
            if not SAFE.match(database):
                raise SystemExit("an unexpected database name: " + database)
            tables.write(text)
            continue
        m = CREATE.match(text)
        if m:
            if not SAFE.match(m.group(1)):
                raise SystemExit("an unexpected table name: " + m.group(1))
            create = (m.group(1), [])
            continue
        m = INSERT.match(text)
        if m:
            name = "%s.%s" % (database, m.group(1))
            f = data.get(name)
            if f is None:
                f = open(os.path.join(out, "data", name + ".sql"), "w", encoding="utf-8")
                f.write(SESSION)
                f.write("USE `%s`;\n" % database)
                data[name] = f
            f.write(text)
            continue
        if SKIP.match(text):
            continue
        tables.write(checked(text))
    for f in list(data.values()) + [tables, foreign, after]:
        f.close()
    if create is not None:
        raise SystemExit("the dump ends inside CREATE TABLE `%s`: it's cut off" % create[0])
    if position is None:
        raise SystemExit("the dump has no binlog position (made without --source-data=2?)")
    with open(os.path.join(out, "position"), "w") as f:
        f.write("%s %s\n" % position)
    print("%d tables with rows" % len(data), file=sys.stderr)


if __name__ == "__main__":
    if len(sys.argv) != 2:
        raise SystemExit("usage: restore-split.py <empty folder>")
    main(sys.argv[1])
