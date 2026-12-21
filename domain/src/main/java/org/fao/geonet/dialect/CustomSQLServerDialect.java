/*
 * Copyright (C) 2001-2016 Food and Agriculture Organization of the
 * United Nations (FAO-UN), United Nations World Food Programme (WFP)
 * and United Nations Environment Programme (UNEP)
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 2 of the License, or (at
 * your option) any later version.
 *
 * This program is distributed in the hope that it will be useful, but
 * WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU
 * General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program; if not, write to the Free Software
 * Foundation, Inc., 51 Franklin St, Fifth Floor, Boston, MA 02110-1301, USA
 *
 * Contact: Jeroen Ticheler - FAO - Viale delle Terme di Caracalla 2,
 * Rome - Italy. email: geonetwork@osgeo.org
 */

package org.fao.geonet.dialect;

import org.hibernate.boot.Metadata;
import org.hibernate.boot.model.naming.Identifier;
import org.hibernate.boot.model.relational.SqlStringGenerationContext;
import org.hibernate.dialect.Dialect;
import org.hibernate.dialect.SQLServer2012Dialect;
import org.hibernate.dialect.unique.DefaultUniqueDelegate;
import org.hibernate.dialect.unique.UniqueDelegate;
import org.hibernate.mapping.Column;
import org.hibernate.mapping.UniqueKey;

import java.util.regex.Pattern;

/**
 * SQL Server cannot index varchar(max) or nvarchar(max) keys directly (Gnos#567).
 * The hash is byte-exact, even under a case-insensitive collation. Filtering on
 * the source column allows multiple NULLs, as on PostgreSQL.
 */
public class CustomSQLServerDialect extends SQLServer2012Dialect {
    private final UniqueDelegate uniqueDelegate = new HashUniqueDelegate(this);

    @Override
    public UniqueDelegate getUniqueDelegate() {
        return uniqueDelegate;
    }

    private static final class HashUniqueDelegate extends DefaultUniqueDelegate {
        private static final Pattern MAX_TEXT = Pattern.compile(
            "(?:n?varchar|\\[n?varchar\\])\\s*\\(\\s*max\\s*\\)", Pattern.CASE_INSENSITIVE);

        HashUniqueDelegate(Dialect dialect) {
            super(dialect);
        }

        private boolean usesHash(UniqueKey key, Metadata metadata) {
            if (key.getColumnSpan() != 1) {
                return false;
            }
            // A table-level @UniqueConstraint can refer to a column by name alone.
            Column column = key.getColumn(0);
            Column mapped = key.getTable().getColumn(column);
            return MAX_TEXT.matcher((mapped == null ? column : mapped).getSqlType(dialect, metadata)).lookingAt();
        }

        @Override
        public String getAlterTableToAddUniqueKeyCommand(UniqueKey key, Metadata metadata,
                                                        SqlStringGenerationContext context) {
            if (!usesHash(key, metadata)) {
                return super.getAlterTableToAddUniqueKeyCommand(key, metadata, context);
            }

            String table = context.format(key.getTable().getQualifiedTableName());
            Column column = key.getColumn(0);
            String source = column.getQuotedName(dialect);
            String hashName = column.getName() + "_sha256";
            String hash = new Identifier(hashName, column.isQuoted()).render(dialect);
            Identifier index = Identifier.toIdentifier(key.getName());
            String object = "OBJECT_ID(" + literal(table) + ")";
            String input = "[" + column.getName().replace("]", "]]") + "]";
            // Compile the index only after the new computed column is visible.
            String createIndex = "CREATE UNIQUE INDEX " + index.render(dialect) + " ON " + table
                + "(" + hash + ") WHERE " + source + " IS NOT NULL";
            return "IF COL_LENGTH(" + literal(table) + ", " + literal(hashName) + ") IS NULL"
                + " ALTER TABLE " + table + " ADD " + hash
                + " AS CAST(HASHBYTES('SHA2_256', " + source + ") AS binary(32)) PERSISTED;"
                // Leave mismatched objects for the v4413 migration to diagnose.
                + " IF COLUMNPROPERTY(" + object + ", " + literal(hashName) + ", 'IsComputed') = 1"
                + " AND EXISTS (SELECT 1 FROM sys.computed_columns AS c JOIN (VALUES"
                + " (" + hashDefinition(input) + "),"
                + " (" + hashDefinition("CONVERT([varchar](max)," + input + ")") + "),"
                + " (" + hashDefinition("CONVERT([nvarchar](max)," + input + ")") + ")"
                + ") AS expected(definition) ON c.definition COLLATE Latin1_General_100_BIN2 = expected.definition"
                + " AND DATALENGTH(c.definition) = DATALENGTH(expected.definition)"
                + " WHERE c.object_id = " + object + " AND c.name = " + literal(hashName)
                + " AND c.is_persisted = 1 AND c.user_type_id = TYPE_ID(N'binary') AND c.max_length = 32)"
                + " AND NOT EXISTS (SELECT 1 FROM sys.indexes WHERE object_id = " + object
                + " AND name = " + literal(index.getText()) + ") EXEC(" + literal(createIndex) + ")";
        }

        private static String hashDefinition(String input) {
            return literal("(CONVERT([binary](32),hashbytes('SHA2_256'," + input + ")))");
        }

        private static String literal(String value) {
            return "N'" + value.replace("'", "''") + "'";
        }

        @Override
        public String getAlterTableToDropUniqueKeyCommand(UniqueKey key, Metadata metadata,
                                                         SqlStringGenerationContext context) {
            // Hibernate 5.6 skips empty commands. Keep the index across DROP_RECREATE_QUIETLY updates.
            return usesHash(key, metadata) ? "" : super.getAlterTableToDropUniqueKeyCommand(key, metadata, context);
        }
    }
}
