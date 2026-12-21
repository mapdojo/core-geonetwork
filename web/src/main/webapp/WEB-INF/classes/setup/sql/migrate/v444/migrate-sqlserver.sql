-- Gnos SQL Server translation of v444/migrate-default.sql for https://github.com/mapdojo/Gnos/issues/567
UPDATE Metadata
SET data = REPLACE(CONVERT(nvarchar(max), data) COLLATE Latin1_General_BIN2,
    N'http://standards.iso.org/iso/19115/-3/srv/2.1', N'http://standards.iso.org/iso/19115/-3/srv/2.0')
WHERE CONVERT(nvarchar(max), data) COLLATE Latin1_General_BIN2 LIKE N'%http://standards.iso.org/iso/19115/-3/srv/2.1%'
  AND CONVERT(varbinary(max), CONVERT(nvarchar(max), schemaId)) = CONVERT(varbinary(max), N'iso19115-3.2018');

UPDATE Settings SET value='4.4.4' WHERE name='system/platform/version';
UPDATE Settings SET value='0' WHERE name='system/platform/subVersion';

UPDATE settings SET name='metadata/history/enabled' WHERE name='system/metadata/history/enabled';
INSERT INTO Settings (name, value, datatype, position, internal) SELECT distinct 'metadata/history/accesslevel', 'Editor', 0, 12021, 'n' from settings WHERE NOT EXISTS (SELECT name FROM Settings WHERE name = 'metadata/history/accesslevel');
