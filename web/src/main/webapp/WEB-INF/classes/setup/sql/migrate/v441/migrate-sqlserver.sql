-- Gnos SQL Server translation of v441/migrate-default.sql for https://github.com/mapdojo/Gnos/issues/567
DECLARE @widen nvarchar(max) = (
    SELECT N'ALTER TABLE Groups ALTER COLUMN name ' + DATA_TYPE + N'(255) COLLATE ' + COLLATION_NAME
         + CASE WHEN IS_NULLABLE = 'YES' THEN N' NULL' ELSE N' NOT NULL' END
    FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = OBJECT_SCHEMA_NAME(OBJECT_ID(N'Groups', N'U'))
      AND TABLE_NAME = 'Groups' AND COLUMN_NAME = 'name'
      AND DATA_TYPE IN ('varchar', 'nvarchar') AND CHARACTER_MAXIMUM_LENGTH BETWEEN 1 AND 254
)
IF @widen IS NOT NULL EXEC sys.sp_executesql @widen;

UPDATE Settings SET value='4.4.1' WHERE name='system/platform/version';
UPDATE Settings SET value='0' WHERE name='system/platform/subVersion';

INSERT INTO Settings (name, value, datatype, position, internal) SELECT distinct 'metadata/pdfReport/headerLogoFileName', '', 0, 12508, 'y' from settings WHERE NOT EXISTS (SELECT name FROM Settings WHERE name = 'metadata/pdfReport/headerLogoFileName');
