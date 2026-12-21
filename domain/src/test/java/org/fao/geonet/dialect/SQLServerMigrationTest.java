// Gnos#567: check the v4413 upgrade as submitted by DbLib.runSQL.
package org.fao.geonet.dialect;

import org.junit.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class SQLServerMigrationTest {
    private static final Path MIGRATION = Path.of(
        "../web/src/main/webapp/WEB-INF/classes/setup/sql/migrate/v4413/migrate-sqlserver.sql");

    @Test
    public void validateBothTablesBeforeDuplicateScansAndGuardedDdl() throws IOException {
        List<String> sql = split(Files.readAllLines(MIGRATION));
        assertEquals(78, sql.size());
        String pageKey = "UK_gifmlyjmyfwsra7xn1crud03t";
        String linksKey = "UK_fwi9l3n3vcxonf7c3x1ntdivx";
        // Preserve spaces inside the catalog literals when checking the validation statements.
        checkValidation("SPG_Page", "link", pageKey, sql.get(0), sql.get(1));
        checkValidation("Links", "url", linksKey, sql.get(2), sql.get(3));
        sql.replaceAll(statement -> statement.replaceAll("\\s+", " "));
        for (String batch : sql.subList(0, 6)) {
            String upper = batch.toUpperCase(Locale.ROOT);
            assertFalse(batch, upper.contains("ALTER ") || upper.contains("CREATE "));
        }
        checkKey("SPG_Page", "link", pageKey, sql.get(4), sql.get(6), sql.get(7));
        checkKey("Links", "url", linksKey, sql.get(5), sql.get(8), sql.get(9));
        assertTrue(sql.get(10).startsWith("INSERT INTO Settings "));
        assertEquals("UPDATE Settings SET value='0' WHERE name='system/platform/subVersion'", sql.get(sql.size() - 1));
    }

    private void checkValidation(String table, String column, String key, String hash, String index) {
        String object = "OBJECT_ID(N'" + table + "')";
        String hashName = column + "_sha256";
        for (String source : List.of("[" + column + "]", "CONVERT([varchar](max),[" + column + "])",
                "CONVERT([nvarchar](max),[" + column + "])")) {
            assertTrue(hash, hash.contains("N'(CONVERT([binary](32),hashbytes(''SHA2_256''," + source + ")))'"));
        }
        String filter = "N'([" + column + "] IS NOT NULL)'";
        assertTrue(index, index.contains("i.filter_definition COLLATE Latin1_General_100_BIN2 = " + filter));
        assertTrue(index, index.contains("DATALENGTH(i.filter_definition) = DATALENGTH(" + filter + ")"));
        hash = hash.replaceAll("\\s+", " ");
        index = index.replaceAll("\\s+", " ");
        assertTrue(hash, hash.startsWith("IF EXISTS (SELECT 1 FROM sys.columns WHERE object_id = " + object
            + " AND name = N'" + hashName + "') AND NOT EXISTS ( SELECT 1 FROM sys.computed_columns AS c "));
        assertTrue(hash, hash.contains("JOIN (VALUES (N'"));
        assertTrue(hash, hash.contains(") AS expected(definition) "
            + "ON c.definition COLLATE Latin1_General_100_BIN2 = expected.definition "
            + "AND DATALENGTH(c.definition) = DATALENGTH(expected.definition)"));
        assertTrue(hash, hash.contains("WHERE c.object_id = " + object + " AND c.name = N'" + hashName
            + "' AND c.is_persisted = 1 AND c.user_type_id = TYPE_ID(N'binary') AND c.max_length = 32"));
        assertTrue(hash, hash.contains("RAISERROR ('" + table + "." + hashName + " must be "));

        assertTrue(index, index.startsWith("IF EXISTS (SELECT 1 FROM sys.indexes WHERE object_id = " + object
            + " AND name = N'" + key + "') AND NOT EXISTS ( SELECT 1 FROM sys.indexes AS i "));
        assertTrue(index, index.contains("JOIN sys.index_columns AS k ON k.object_id = i.object_id "
            + "AND k.index_id = i.index_id WHERE i.object_id = " + object + " AND i.name = N'" + key + "'"));
        assertTrue(index, index.contains("AND i.is_unique = 1 AND i.is_disabled = 0 "
            + "AND i.is_hypothetical = 0 AND i.has_filter = 1"));
        assertTrue(index, index.contains("AND k.key_ordinal = 1 AND COL_NAME(k.object_id, k.column_id) = N'"
            + hashName + "' AND NOT EXISTS ( SELECT 1 FROM sys.index_columns AS extra "
            + "WHERE extra.object_id = i.object_id AND extra.index_id = i.index_id "
            + "AND (extra.key_ordinal > 1 OR extra.is_included_column = 1)"));
        assertTrue(index, index.contains("RAISERROR ('" + table + "." + key + " must be "));
        for (String validation : List.of(hash, index)) {
            assertTrue(validation, validation.endsWith("Drop or rename it before restarting.', 16, 1)"));
            assertFalse(validation, validation.contains("@duplicates"));
            assertFalse(validation, validation.contains("CHARINDEX") || validation.contains("REPLACE"));
        }
    }

    private void checkKey(String table, String column, String key, String check, String add, String index) {
        String missingIndex = "IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE object_id = OBJECT_ID(N'"
            + table + "') AND name = N'" + key + "')";
        assertTrue(check, check.startsWith(missingIndex + " BEGIN "));
        assertTrue(check, check.contains("SELECT @duplicates = COUNT_BIG(*)"));
        assertTrue(check, check.contains("FROM " + table + " WHERE " + column + " IS NOT NULL"));
        assertTrue(check, check.contains("GROUP BY HASHBYTES(''SHA2_256'', val), DATALENGTH(val), "
            + "CONVERT(varbinary(max), val) HAVING COUNT_BIG(*) > 1"));
        assertTrue(check, check.contains("IF @count > 0 RAISERROR ('" + table + "." + column
            + " has %s duplicate values. Resolve them before restarting.', 16, 1, @messageCount) END"));

        for (String batch : List.of(check, add)) {
            assertTrue(batch, batch.contains("WHEN N'text' THEN N'CONVERT(varchar(max), " + column + ")'"));
            assertTrue(batch, batch.contains("WHEN N'ntext' THEN N'CONVERT(nvarchar(max), " + column + ")'"));
            assertTrue(batch, batch.contains("ELSE N'" + column + "' end"));
            assertTrue(batch, batch.contains("col.object_id = OBJECT_ID(N'" + table + "') AND col.name = N'"
                + column + "'"));
        }
        assertTrue(add, add.startsWith("IF COL_LENGTH(N'" + table + "', N'" + column + "_sha256') IS NULL BEGIN "));
        assertTrue(add, add.endsWith("EXEC(N'ALTER TABLE " + table + " ADD " + column
            + "_sha256 AS CAST(HASHBYTES(''SHA2_256'', ' + @source + N') AS binary(32)) PERSISTED') END"));
        assertEquals(missingIndex + " EXEC(N'CREATE UNIQUE INDEX " + key + " ON " + table
            + "(" + column + "_sha256) WHERE " + column + " IS NOT NULL')", index);
    }

    // Mirror both DbLib.runSQL overloads, including case-sensitive substring checks.
    private List<String> split(List<String> lines) {
        List<String> statements = new ArrayList<>();
        StringBuilder sql = new StringBuilder();
        boolean inBlock = false;
        for (String line : lines) {
            if (line.toUpperCase(Locale.ROOT).startsWith("REM") || line.startsWith("--") || line.trim().isEmpty()) {
                continue;
            }
            sql.append(' ').append(line);
            if (!inBlock && line.contains("BEGIN")) {
                inBlock = true;
            } else if (inBlock && line.contains("END")) {
                inBlock = false;
            }
            if (!inBlock && line.endsWith(";")) {
                statements.add(sql.substring(0, sql.length() - 1).trim());
                sql.setLength(0);
            }
        }
        assertFalse(inBlock);
        assertEquals("", sql.toString());
        return statements;
    }
}
