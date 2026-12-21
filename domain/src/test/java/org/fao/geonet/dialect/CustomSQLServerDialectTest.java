// Gnos#567: compare the entire persistence unit offline, including Hibernate's update path.
package org.fao.geonet.dialect;

import org.hibernate.boot.Metadata;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.model.relational.SqlStringGenerationContext;
import org.hibernate.boot.model.relational.internal.SqlStringGenerationContextImpl;
import org.hibernate.boot.registry.StandardServiceRegistry;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.hibernate.dialect.Dialect;
import org.hibernate.dialect.SQLServer2012Dialect;
import org.hibernate.dialect.unique.UniqueDelegate;
import org.hibernate.engine.jdbc.internal.FormatStyle;
import org.hibernate.mapping.Column;
import org.hibernate.mapping.Table;
import org.hibernate.mapping.UniqueKey;
import org.hibernate.tool.schema.internal.DefaultSchemaFilter;
import org.hibernate.tool.schema.internal.ExceptionHandlerHaltImpl;
import org.hibernate.tool.schema.internal.GroupedSchemaMigratorImpl;
import org.hibernate.tool.schema.internal.HibernateSchemaManagementTool;
import org.hibernate.tool.schema.internal.SchemaCreatorImpl;
import org.hibernate.tool.schema.internal.exec.GenerationTarget;
import org.hibernate.tool.schema.spi.ExecutionOptions;
import org.hibernate.tool.schema.spi.SchemaManagementTool;
import org.hibernate.tool.schema.spi.SchemaManagementToolCoordinator;
import org.junit.BeforeClass;
import org.junit.Test;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.beans.factory.xml.XmlBeanDefinitionReader;
import org.springframework.context.expression.StandardBeanExpressionResolver;
import org.springframework.core.io.ClassPathResource;
import org.springframework.orm.jpa.persistenceunit.DefaultPersistenceUnitManager;
import org.springframework.orm.jpa.vendor.Database;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;

import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.UniqueConstraint;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class CustomSQLServerDialectTest {
    private static final String DOMAIN = "org.fao.geonet.domain";
    private static Schema parent;
    private static Schema custom;

    @BeforeClass
    public static void generateSchemas() throws IOException {
        parent = new Schema(new SQLServer2012Dialect());
        custom = new Schema(new CustomSQLServerDialect());
        write("sqlserver-dialect-ddl.sql", custom.create);
        write("sqlserver-dialect-uk-update.sql", custom.update);
        String linksAdd = custom.update.stream()
            .filter(sql -> sql.startsWith("IF COL_LENGTH(N'Links', N'url_sha256')"))
            .findFirst().orElseThrow();
        write("sqlserver-hibernate-first-wrong-column.sql", List.of(
            "ALTER TABLE Links ADD url_sha256 binary(32) NULL;", linksAdd));
    }

    private static void write(String name, List<String> statements) throws IOException {
        assertFalse(statements.isEmpty());
        for (String sql : statements) {
            assertFalse(sql, sql.isBlank() || sql.contains("\n") || sql.contains("\r"));
        }
        Files.writeString(Path.of("target", name), String.join("\nGO\n", statements) + "\nGO\n");
    }

    @Test
    public void onlyTwoConstraintsChangeInFullCreate() {
        assertHashReplacements(parent.create, custom.create, false);
    }

    @Test
    public void updateSkipsOnlyTheTwoHashDrops() {
        assertHashReplacements(parent.update, custom.update, true);
    }

    private void assertHashReplacements(List<String> original, List<String> actual, boolean update) {
        List<String> expected = new ArrayList<>(original);
        replaceKey(expected, update, "SPG_Page", "link", "UK_gifmlyjmyfwsra7xn1crud03t");
        replaceKey(expected, update, "Links", "url", "UK_fwi9l3n3vcxonf7c3x1ntdivx");
        assertEquals(expected, actual);
        for (String sql : actual) {
            assertFalse(sql, sql.contains("unique (link)") || sql.contains("unique (url)"));
        }
    }

    private void replaceKey(List<String> commands, boolean update, String table, String column, String key) {
        String alter = "alter table " + table;
        if (update) {
            assertTrue(commands.remove(alter + " drop constraint " + key));
        }
        String original = alter + " add constraint " + key + " unique (" + column + ")";
        int position = commands.indexOf(original);
        assertTrue(original, position >= 0);
        commands.set(position, "IF COL_LENGTH(N'" + table + "', N'" + column + "_sha256') IS NULL"
            + " ALTER TABLE " + table + " ADD " + column + "_sha256 AS CAST(HASHBYTES('SHA2_256', "
            + column + ") AS binary(32)) PERSISTED;"
            + " IF COLUMNPROPERTY(OBJECT_ID(N'" + table + "'), N'" + column + "_sha256', 'IsComputed') = 1"
            + " AND EXISTS (SELECT 1 FROM sys.computed_columns AS c JOIN (VALUES"
            + " (N'(CONVERT([binary](32),hashbytes(''SHA2_256'',[" + column + "])))'),"
            + " (N'(CONVERT([binary](32),hashbytes(''SHA2_256'',CONVERT([varchar](max),[" + column + "]))))'),"
            + " (N'(CONVERT([binary](32),hashbytes(''SHA2_256'',CONVERT([nvarchar](max),[" + column + "]))))')"
            + ") AS expected(definition) ON c.definition COLLATE Latin1_General_100_BIN2 = expected.definition"
            + " AND DATALENGTH(c.definition) = DATALENGTH(expected.definition)"
            + " WHERE c.object_id = OBJECT_ID(N'" + table + "') AND c.name = N'" + column + "_sha256'"
            + " AND c.is_persisted = 1 AND c.user_type_id = TYPE_ID(N'binary') AND c.max_length = 32)"
            + " AND NOT EXISTS (SELECT 1 FROM sys.indexes WHERE object_id = OBJECT_ID(N'" + table
            + "') AND name = N'" + key + "') EXEC(N'CREATE UNIQUE INDEX " + key + " ON " + table
            + "(" + column + "_sha256) WHERE " + column + " IS NOT NULL')");
    }

    @Entity
    @javax.persistence.Table(name = "Definitions", uniqueConstraints = {
        @UniqueConstraint(name = "UK_spaced", columnNames = "spaced"),
        @UniqueConstraint(name = "UK_collated", columnNames = "collated"),
        @UniqueConstraint(name = "UK_bracketed", columnNames = "bracketed"),
        @UniqueConstraint(name = "UK_bracketedUnicode", columnNames = "bracketedUnicode"),
        @UniqueConstraint(name = "UK_bounded", columnNames = "bounded"),
        @UniqueConstraint(name = "UK_bytes", columnNames = "bytes")
    })
    public static class Definitions {
        @Id
        private long id;
        @javax.persistence.Column(columnDefinition = "varchar (max)")
        private String spaced;
        @javax.persistence.Column(columnDefinition = "nvarchar(max) COLLATE Latin1_General_100_BIN2")
        private String collated;
        @javax.persistence.Column(columnDefinition = "[varchar](max)")
        private String bracketed;
        @javax.persistence.Column(columnDefinition = "[nvarchar](max)")
        private String bracketedUnicode;
        @javax.persistence.Column(columnDefinition = "varchar(4000)")
        private String bounded;
        @javax.persistence.Column(columnDefinition = "varbinary(max)")
        private byte[] bytes;
    }

    @Test
    public void onlyMaxTextDefinitionsUseHashes() {
        Schema standard = new Schema(new SQLServer2012Dialect(), Definitions.class);
        Schema replacement = new Schema(new CustomSQLServerDialect(), Definitions.class);
        assertDefinitionKeys(standard.create, replacement.create, false);
        assertDefinitionKeys(standard.update, replacement.update, true);
    }

    private void assertDefinitionKeys(List<String> original, List<String> actual, boolean update) {
        List<String> expected = new ArrayList<>(original);
        for (String name : List.of("spaced", "collated", "bracketed", "bracketedUnicode")) {
            replaceKey(expected, update, "Definitions", name, "UK_" + name);
        }
        for (String name : List.of("bounded", "bytes")) {
            assertTrue(expected.contains("alter table Definitions add constraint UK_" + name + " unique (" + name + ")"));
        }
        assertEquals(expected, actual);
    }

    @Test
    public void syntheticKeysRespectTypeArityAndSchema() {
        Dialect dialect = new CustomSQLServerDialect();
        try (StandardServiceRegistry registry = registry(dialect)) {
            Metadata metadata = new MetadataSources(registry).buildMetadata();
            SqlStringGenerationContext context = SqlStringGenerationContextImpl.forTests(
                metadata.getDatabase().getJdbcEnvironment());
            Table table = new Table("Sample");
            table.setSchema("archive");
            Column wide = new Column("wide");
            wide.setSqlType("nVarChar( MAX )");
            Column bounded = new Column("bounded");
            bounded.setSqlType("varchar(255)");
            UniqueKey single = table.getOrCreateUniqueKey("UK_wide");
            table.addColumn(wide);
            single.addColumn(new Column("wide"));
            UniqueDelegate delegate = dialect.getUniqueDelegate();
            String sql = delegate.getAlterTableToAddUniqueKeyCommand(single, metadata, context);
            assertTrue(sql, sql.contains("COL_LENGTH(N'archive.Sample', N'wide_sha256')"));
            assertTrue(sql, sql.contains("ALTER TABLE archive.Sample ADD wide_sha256"));
            assertTrue(sql, sql.contains("OBJECT_ID(N'archive.Sample')"));
            assertTrue(sql, sql.contains("CREATE UNIQUE INDEX UK_wide ON archive.Sample(wide_sha256)"));
            assertEquals("", delegate.getAlterTableToDropUniqueKeyCommand(single, metadata, context));

            UniqueKey shortKey = table.getOrCreateUniqueKey("UK_short");
            shortKey.addColumn(bounded);
            UniqueKey composite = table.getOrCreateUniqueKey("UK_both");
            composite.addColumn(wide);
            composite.addColumn(bounded);
            UniqueDelegate standard = new SQLServer2012Dialect().getUniqueDelegate();
            for (UniqueKey key : List.of(shortKey, composite)) {
                assertEquals(standard.getAlterTableToAddUniqueKeyCommand(key, metadata, context),
                    delegate.getAlterTableToAddUniqueKeyCommand(key, metadata, context));
                assertEquals(standard.getAlterTableToDropUniqueKeyCommand(key, metadata, context),
                    delegate.getAlterTableToDropUniqueKeyCommand(key, metadata, context));
            }
        }
    }

    @Test
    public void productionAdapterOverridesOnlySqlServer() {
        for (String value : List.of("SQL_SERVER", " SQL_SERVER ", "H2", "POSTGRESQL")) {
            DefaultListableBeanFactory factory = new DefaultListableBeanFactory();
            factory.setBeanExpressionResolver(new StandardBeanExpressionResolver());
            factory.registerSingleton("jpaVendorAdapterDatabaseParam", value);
            XmlBeanDefinitionReader reader = new XmlBeanDefinitionReader(factory);
            reader.setValidationMode(XmlBeanDefinitionReader.VALIDATION_NONE);
            reader.loadBeanDefinitions(new ClassPathResource("config-spring-geonetwork.xml"));
            HibernateJpaVendorAdapter adapter = factory.getBean("jpaVendorAdapter", HibernateJpaVendorAdapter.class);
            Database database = Database.valueOf(value.trim());
            HibernateJpaVendorAdapter standard = new HibernateJpaVendorAdapter();
            standard.setDatabase(database);
            Object expected = database == Database.SQL_SERVER ? CustomSQLServerDialect.class.getName()
                : standard.getJpaPropertyMap().get("hibernate.dialect");
            assertEquals(value, expected, adapter.getJpaPropertyMap().get("hibernate.dialect"));
        }
    }

    private static StandardServiceRegistry registry(Dialect dialect) {
        return new StandardServiceRegistryBuilder()
            .applySetting("hibernate.dialect", dialect)
            .applySetting("hibernate.temp.use_jdbc_metadata_defaults", false)
            .build();
    }

    private static class Schema {
        final List<String> create;
        final List<String> update;

        Schema(Dialect dialect, Class<?>... entities) {
            try (StandardServiceRegistry registry = registry(dialect)) {
                MetadataSources sources = new MetadataSources(registry);
                if (entities.length == 0) {
                    DefaultPersistenceUnitManager units = new DefaultPersistenceUnitManager();
                    units.setPersistenceXmlLocations();
                    units.setPackagesToScan(DOMAIN);
                    units.preparePersistenceUnitInfos();
                    sources.addPackage(DOMAIN);
                    units.obtainDefaultPersistenceUnitInfo().getManagedClassNames().forEach(sources::addAnnotatedClassName);
                } else {
                    for (Class<?> entity : entities) {
                        sources.addAnnotatedClass(entity);
                    }
                }
                Metadata metadata = sources.buildMetadata();
                create = new SchemaCreatorImpl(registry).generateCreationCommands(metadata, false);
                UpdateCollector collector = new UpdateCollector(registry);
                SqlStringGenerationContext context = SqlStringGenerationContextImpl.forTests(
                    metadata.getDatabase().getJdbcEnvironment());
                for (Table table : metadata.collectTableMappings()) {
                    table.getUniqueKeyIterator().forEachRemaining(key -> {
                        if (key.getColumnSpan() > 1) {
                            for (Column column : key.getColumns()) {
                                String type = table.getColumn(column).getSqlType(dialect, metadata);
                                assertFalse(key.toString(), type.matches("(?is)(?:n?varchar|\\[n?varchar\\])\\s*\\(\\s*max\\s*\\).*"));
                            }
                        }
                    });
                    collector.collect(table, dialect, metadata, context);
                }
                update = collector.commands;
            }
        }
    }

    // No existing index metadata, so Hibernate attempts both drop and add for every key.
    private static class UpdateCollector extends GroupedSchemaMigratorImpl implements GenerationTarget {
        final List<String> commands = new ArrayList<>();
        private final ExecutionOptions options = SchemaManagementToolCoordinator.buildExecutionOptions(
            Map.of(), ExceptionHandlerHaltImpl.INSTANCE);

        UpdateCollector(StandardServiceRegistry registry) {
            super((HibernateSchemaManagementTool) registry.getService(SchemaManagementTool.class),
                DefaultSchemaFilter.INSTANCE);
        }

        void collect(Table table, Dialect dialect, Metadata metadata, SqlStringGenerationContext context) {
            applyUniqueKeys(table, null, dialect, metadata, FormatStyle.NONE.getFormatter(), options, context, this);
        }

        @Override public void prepare() {}
        @Override public void accept(String command) { commands.add(command); }
        @Override public void release() {}
    }
}
