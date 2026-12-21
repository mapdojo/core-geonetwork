// Gnos SQL Server page schema checks for https://github.com/mapdojo/Gnos/issues/567
package org.fao.geonet.domain.page;

import org.hibernate.boot.Metadata;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.model.relational.SqlStringGenerationContext;
import org.hibernate.boot.model.relational.internal.SqlStringGenerationContextImpl;
import org.hibernate.boot.registry.StandardServiceRegistry;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.hibernate.dialect.Dialect;
import org.hibernate.dialect.H2Dialect;
import org.hibernate.dialect.Oracle12cDialect;
import org.hibernate.dialect.PostgreSQL95Dialect;
import org.hibernate.dialect.SQLServer2012Dialect;
import org.hibernate.mapping.Table;
import org.hibernate.tool.schema.extract.internal.TableInformationImpl;
import org.junit.Test;
import org.springframework.orm.jpa.persistenceunit.DefaultPersistenceUnitManager;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Checks the page flag default in generated DDL for SQL Server, PostgreSQL, H2 and Oracle.
 * The MySQL family needs a dialect-specific default before upstream submission (Gnos#567).
 */
public class PageSchemaTest {
    private static final String DOMAIN = "org.fao.geonet.domain";
    private static final List<String> FLAGS = List.of("showOnNonApproved", "showOnApproved", "showWhenWorkflowDisabled");

    @Test
    public void sqlServer() throws IOException {
        List<String> ddl = checkSchema(new SQLServer2012Dialect(), "bit");
        String sql = String.join(";\n", ddl) + ";\n";
        assertFalse(sql, sql.toLowerCase(Locale.ROOT).contains("boolean"));
        Files.writeString(Path.of("target", "sqlserver-page-ddl.sql"), sql);
    }

    @Test
    public void postgresql() {
        checkSchema(new PostgreSQL95Dialect(), "boolean");
    }

    // Oracle DDL generation only.
    @Test
    public void oracle() {
        checkSchema(new Oracle12cDialect(), "number(1,0)");
    }

    @Test
    public void h2DefaultsOnCreationAndUpgrade() throws SQLException {
        List<String> ddl = checkSchema(new H2Dialect(), "boolean");
        try (Connection connection = DriverManager.getConnection("jdbc:h2:mem:");
             Statement statement = connection.createStatement()) {
            statement.execute(ddl.get(0));
            statement.execute("insert into SPG_Page (language, linkText, format, label, status) "
                + "values ('eng', 'home', 'HTML', 'Home', 'PUBLIC')");
            assertVisible(statement);
            statement.execute("drop table SPG_Page");
            statement.execute("create table SPG_Page (language varchar(3))");
            statement.execute("insert into SPG_Page values ('eng')");
            for (String alter : ddl.subList(1, ddl.size())) {
                statement.execute(alter);
            }
            assertVisible(statement);
        }
    }

    private void assertVisible(Statement statement) throws SQLException {
        try (ResultSet rows = statement.executeQuery("select * from SPG_Page")) {
            assertTrue(rows.next());
            for (String flag : FLAGS) {
                assertTrue(flag, rows.getBoolean(flag));
            }
            assertFalse(rows.next());
        }
    }

    private List<String> checkSchema(Dialect dialect, String type) {
        try (StandardServiceRegistry registry = new StandardServiceRegistryBuilder()
            .applySetting("hibernate.dialect", dialect)
            .applySetting("hibernate.temp.use_jdbc_metadata_defaults", false)
            .build()) {
            DefaultPersistenceUnitManager units = new DefaultPersistenceUnitManager();
            units.setPersistenceXmlLocations();
            units.setPackagesToScan(DOMAIN);
            units.preparePersistenceUnitInfos();
            MetadataSources sources = new MetadataSources(registry).addPackage(DOMAIN);
            units.obtainDefaultPersistenceUnitInfo().getManagedClassNames().forEach(sources::addAnnotatedClassName);
            Metadata metadata = sources.buildMetadata();
            Table page = metadata.getEntityBinding(Page.class.getName()).getTable();
            SqlStringGenerationContext context = SqlStringGenerationContextImpl.forTests(
                metadata.getDatabase().getJdbcEnvironment());
            String create = dialect.getTableExporter().getSqlCreateStrings(page, metadata, context)[0];
            assertTrue(create, create.startsWith("create table SPG_Page ("));

            TableInformationImpl empty = new TableInformationImpl(null, context.getIdentifierHelper(),
                page.getQualifiedTableName(), true, null);
            List<String> alters = new ArrayList<>();
            page.sqlAlterStrings(dialect, metadata, empty, context).forEachRemaining(alters::add);
            List<String> ddl = new ArrayList<>();
            ddl.add(create);
            String add = dialect.getAlterTableString("SPG_Page") + " " + dialect.getAddColumnString() + " ";
            for (String flag : FLAGS) {
                String definition = flag + " " + type + " default '1' not null";
                assertTrue(create, create.contains(definition));
                ddl.add(alters.stream()
                    .filter(sql -> sql.equals(add + definition))
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("Missing " + definition + " in " + alters)));
            }
            return ddl;
        }
    }
}
