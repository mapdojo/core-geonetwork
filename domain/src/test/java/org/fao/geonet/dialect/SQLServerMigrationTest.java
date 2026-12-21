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
    public void bothChecksPrecedeAllDdlAndEachBatchIsGuarded() throws IOException {
        List<String> sql = split(Files.readAllLines(MIGRATION));
        assertEquals(68 + 6, sql.size());
        // Ignore indentation in the assertions only, after DbLib splitting.
        sql.replaceAll(statement -> statement.replaceAll("\\s+", " "));
        checkKey("SPG_Page", "link", "UK_gifmlyjmyfwsra7xn1crud03t", sql.get(0), sql.get(2), sql.get(3));
        checkKey("Links", "url", "UK_fwi9l3n3vcxonf7c3x1ntdivx", sql.get(1), sql.get(4), sql.get(5));
        assertTrue(sql.get(6).startsWith("INSERT INTO Settings "));
        assertEquals("UPDATE Settings SET value='0' WHERE name='system/platform/subVersion'", sql.get(sql.size() - 1));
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
        assertFalse(check, check.contains("ALTER TABLE") || check.contains("CREATE UNIQUE INDEX"));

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
