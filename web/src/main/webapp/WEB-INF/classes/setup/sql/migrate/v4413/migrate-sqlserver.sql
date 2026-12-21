-- Gnos SQL Server translation of v4413/migrate-default.sql for https://github.com/mapdojo/Gnos/issues/567
INSERT INTO Settings (name, value, datatype, position, internal) SELECT distinct 'system/metadataprivs/publication/managepublicationdate', 'false', 2, 9182, 'n' from settings WHERE NOT EXISTS (SELECT name FROM Settings WHERE name = 'system/metadataprivs/publication/managepublicationdate');
UPDATE Settings SET position=9183 WHERE name='system/metadataprivs/publication/notificationLevel';
UPDATE Settings SET position=9184 WHERE name='system/metadataprivs/publication/notificationGroups';

IF COL_LENGTH('SPG_Page', 'showOnNonApproved') IS NULL ALTER TABLE SPG_Page ADD showOnNonApproved bit NOT NULL CONSTRAINT DF_SPG_Page_showOnNonApproved DEFAULT 1;
IF COL_LENGTH('SPG_Page', 'showOnApproved') IS NULL ALTER TABLE SPG_Page ADD showOnApproved bit NOT NULL CONSTRAINT DF_SPG_Page_showOnApproved DEFAULT 1;
IF COL_LENGTH('SPG_Page', 'showWhenWorkflowDisabled') IS NULL ALTER TABLE SPG_Page ADD showWhenWorkflowDisabled bit NOT NULL CONSTRAINT DF_SPG_Page_showWhenWorkflowDisabled DEFAULT 1;

UPDATE Settings SET name='metadata/save/forceValidationOnMdSave', position = 12005 WHERE name='metadata/workflow/forceValidationOnMdSave';

UPDATE Settings SET name='metadata/publication/allowPublishInvalidMd', position = 12023 WHERE name='metadata/workflow/allowPublishInvalidMd';

UPDATE Settings SET name='metadata/publication/automaticUnpublishInvalidMd', position = 12024 WHERE name='metadata/workflow/automaticUnpublishInvalidMd';

INSERT INTO Settings (name, value, datatype, position, internal)
SELECT 'metadata/publication/enableScheduledPublication', 'false', 2, 12023, 'n'
WHERE NOT EXISTS (SELECT 1 FROM Settings WHERE name='metadata/publication/enableScheduledPublication');

INSERT INTO Settings (name, value, datatype, position, internal) SELECT distinct 'system/metadata/thesaurusUrlAllowlist', '', 0, 9162, 'n' from settings WHERE NOT EXISTS (SELECT name FROM Settings WHERE name = 'system/metadata/thesaurusUrlAllowlist');

UPDATE Settings SET position = '9164' WHERE name = 'metadata/vcs/enable' AND position = '9161';

IF EXISTS (
    SELECT CONVERT(varbinary(max), CONVERT(nvarchar(max), name)),
           CONVERT(varbinary(max), CONVERT(nvarchar(max), reserved)),
           displayorder,
           CONVERT(varbinary(max), CONVERT(nvarchar(max), type)),
           CONVERT(varbinary(max), CONVERT(nvarchar(max), notificationLevel))
    FROM StatusValues WHERE id = 101
    EXCEPT
    SELECT CONVERT(varbinary(max), N'scheduledPublicationTask'),
           CONVERT(varbinary(max), N'n'),
           101,
           CONVERT(varbinary(max), N'task'),
           CONVERT(varbinary(max), N'statusUserOwner')
)
    RAISERROR ('StatusValues id 101 conflicts with scheduledPublicationTask', 16, 1)
ELSE
    INSERT INTO StatusValues (id, name, reserved, displayorder, type, notificationLevel)
    SELECT 101, 'scheduledPublicationTask', 'n', 101, 'task', 'statusUserOwner'
    WHERE NOT EXISTS (SELECT 1 FROM StatusValues WHERE id = 101);

DECLARE @restart bigint = (SELECT COALESCE(MAX(CONVERT(bigint, id)), 0) + 1 FROM StatusValues)
IF @restart < 102 SET @restart = 102
DECLARE @sql nvarchar(128) = N'ALTER SEQUENCE status_value_id_seq RESTART WITH ' + CONVERT(nvarchar(20), @restart)
IF EXISTS (
    SELECT 1 FROM sys.sequences
    WHERE object_id = OBJECT_ID(N'status_value_id_seq', N'SO')
      AND CONVERT(bigint, current_value) < @restart
)
    EXEC sys.sp_executesql @sql;

-- The insert guards use the column collation, but Localized requires exact map keys.
IF EXISTS (
    SELECT 1 FROM StatusValuesDes AS des
    JOIN (VALUES ('ara'), ('arm'), ('aze'), ('cat'), ('chi'), ('dan'), ('dut'), ('eng'), ('fin'), ('fre'),
                 ('geo'), ('ger'), ('ita'), ('nor'), ('pol'), ('por'), ('rum'), ('rus'), ('slo'), ('spa'),
                 ('swe'), ('tur'), ('ukr'), ('vie'), ('wel')) AS expected(langid)
      ON des.langid = expected.langid
    WHERE des.iddes = 101
      AND (CONVERT(varbinary(max), CONVERT(nvarchar(max), des.langid)) <>
           CONVERT(varbinary(max), CONVERT(nvarchar(max), expected.langid))
           OR des.label IS NULL
           OR CONVERT(varbinary(max), CONVERT(nvarchar(max), des.label)) <>
              CONVERT(varbinary(max), CASE WHEN expected.langid = 'fre' THEN N'Publication programmée' ELSE N'Scheduled publication' END))
)
    RAISERROR ('StatusValuesDes id 101 conflicts with scheduledPublicationTask language keys or labels', 16, 1);

INSERT INTO StatusValuesDes (iddes, langid, label) SELECT 101, 'ara', N'Scheduled publication'
WHERE NOT EXISTS (SELECT 1 FROM StatusValuesDes WHERE iddes = 101 AND langid = 'ara');
INSERT INTO StatusValuesDes (iddes, langid, label) SELECT 101, 'arm', N'Scheduled publication'
WHERE NOT EXISTS (SELECT 1 FROM StatusValuesDes WHERE iddes = 101 AND langid = 'arm');
INSERT INTO StatusValuesDes (iddes, langid, label) SELECT 101, 'aze', N'Scheduled publication'
WHERE NOT EXISTS (SELECT 1 FROM StatusValuesDes WHERE iddes = 101 AND langid = 'aze');
INSERT INTO StatusValuesDes (iddes, langid, label) SELECT 101, 'cat', N'Scheduled publication'
WHERE NOT EXISTS (SELECT 1 FROM StatusValuesDes WHERE iddes = 101 AND langid = 'cat');
INSERT INTO StatusValuesDes (iddes, langid, label) SELECT 101, 'chi', N'Scheduled publication'
WHERE NOT EXISTS (SELECT 1 FROM StatusValuesDes WHERE iddes = 101 AND langid = 'chi');
INSERT INTO StatusValuesDes (iddes, langid, label) SELECT 101, 'dan', N'Scheduled publication'
WHERE NOT EXISTS (SELECT 1 FROM StatusValuesDes WHERE iddes = 101 AND langid = 'dan');
INSERT INTO StatusValuesDes (iddes, langid, label) SELECT 101, 'dut', N'Scheduled publication'
WHERE NOT EXISTS (SELECT 1 FROM StatusValuesDes WHERE iddes = 101 AND langid = 'dut');
INSERT INTO StatusValuesDes (iddes, langid, label) SELECT 101, 'eng', N'Scheduled publication'
WHERE NOT EXISTS (SELECT 1 FROM StatusValuesDes WHERE iddes = 101 AND langid = 'eng');
INSERT INTO StatusValuesDes (iddes, langid, label) SELECT 101, 'fin', N'Scheduled publication'
WHERE NOT EXISTS (SELECT 1 FROM StatusValuesDes WHERE iddes = 101 AND langid = 'fin');
INSERT INTO StatusValuesDes (iddes, langid, label) SELECT 101, 'fre', N'Publication programmée'
WHERE NOT EXISTS (SELECT 1 FROM StatusValuesDes WHERE iddes = 101 AND langid = 'fre');
INSERT INTO StatusValuesDes (iddes, langid, label) SELECT 101, 'geo', N'Scheduled publication'
WHERE NOT EXISTS (SELECT 1 FROM StatusValuesDes WHERE iddes = 101 AND langid = 'geo');
INSERT INTO StatusValuesDes (iddes, langid, label) SELECT 101, 'ger', N'Scheduled publication'
WHERE NOT EXISTS (SELECT 1 FROM StatusValuesDes WHERE iddes = 101 AND langid = 'ger');
INSERT INTO StatusValuesDes (iddes, langid, label) SELECT 101, 'ita', N'Scheduled publication'
WHERE NOT EXISTS (SELECT 1 FROM StatusValuesDes WHERE iddes = 101 AND langid = 'ita');
INSERT INTO StatusValuesDes (iddes, langid, label) SELECT 101, 'nor', N'Scheduled publication'
WHERE NOT EXISTS (SELECT 1 FROM StatusValuesDes WHERE iddes = 101 AND langid = 'nor');
INSERT INTO StatusValuesDes (iddes, langid, label) SELECT 101, 'pol', N'Scheduled publication'
WHERE NOT EXISTS (SELECT 1 FROM StatusValuesDes WHERE iddes = 101 AND langid = 'pol');
INSERT INTO StatusValuesDes (iddes, langid, label) SELECT 101, 'por', N'Scheduled publication'
WHERE NOT EXISTS (SELECT 1 FROM StatusValuesDes WHERE iddes = 101 AND langid = 'por');
INSERT INTO StatusValuesDes (iddes, langid, label) SELECT 101, 'rum', N'Scheduled publication'
WHERE NOT EXISTS (SELECT 1 FROM StatusValuesDes WHERE iddes = 101 AND langid = 'rum');
INSERT INTO StatusValuesDes (iddes, langid, label) SELECT 101, 'rus', N'Scheduled publication'
WHERE NOT EXISTS (SELECT 1 FROM StatusValuesDes WHERE iddes = 101 AND langid = 'rus');
INSERT INTO StatusValuesDes (iddes, langid, label) SELECT 101, 'slo', N'Scheduled publication'
WHERE NOT EXISTS (SELECT 1 FROM StatusValuesDes WHERE iddes = 101 AND langid = 'slo');
INSERT INTO StatusValuesDes (iddes, langid, label) SELECT 101, 'spa', N'Scheduled publication'
WHERE NOT EXISTS (SELECT 1 FROM StatusValuesDes WHERE iddes = 101 AND langid = 'spa');
INSERT INTO StatusValuesDes (iddes, langid, label) SELECT 101, 'swe', N'Scheduled publication'
WHERE NOT EXISTS (SELECT 1 FROM StatusValuesDes WHERE iddes = 101 AND langid = 'swe');
INSERT INTO StatusValuesDes (iddes, langid, label) SELECT 101, 'tur', N'Scheduled publication'
WHERE NOT EXISTS (SELECT 1 FROM StatusValuesDes WHERE iddes = 101 AND langid = 'tur');
INSERT INTO StatusValuesDes (iddes, langid, label) SELECT 101, 'ukr', N'Scheduled publication'
WHERE NOT EXISTS (SELECT 1 FROM StatusValuesDes WHERE iddes = 101 AND langid = 'ukr');
INSERT INTO StatusValuesDes (iddes, langid, label) SELECT 101, 'vie', N'Scheduled publication'
WHERE NOT EXISTS (SELECT 1 FROM StatusValuesDes WHERE iddes = 101 AND langid = 'vie');
INSERT INTO StatusValuesDes (iddes, langid, label) SELECT 101, 'wel', N'Scheduled publication'
WHERE NOT EXISTS (SELECT 1 FROM StatusValuesDes WHERE iddes = 101 AND langid = 'wel');

INSERT INTO Settings (name, value, datatype, position, internal) SELECT distinct 'system/metadata/recordCreationDateFromXml', 'false', 2, 9190, 'n' from settings WHERE NOT EXISTS (SELECT name FROM Settings WHERE name = 'system/metadata/recordCreationDateFromXml');

UPDATE SelectionsDes SET label = 'Favorite records' WHERE iddes = 0 AND langid = 'ara';
UPDATE SelectionsDes SET label = 'Favorite records' WHERE iddes = 0 AND langid = 'arm';
UPDATE SelectionsDes SET label = 'Favorite records' WHERE iddes = 0 AND langid = 'aze';
UPDATE SelectionsDes SET label = 'Registres preferits' WHERE iddes = 0 AND langid = 'cat';
UPDATE SelectionsDes SET label = 'Favorite records' WHERE iddes = 0 AND langid = 'chi';
UPDATE SelectionsDes SET label = 'Favoritposter' WHERE iddes = 0 AND langid = 'dan';
UPDATE SelectionsDes SET label = 'Favoriete records' WHERE iddes = 0 AND langid = 'dut';
UPDATE SelectionsDes SET label = 'Favorite records' WHERE iddes = 0 AND langid = 'eng';
UPDATE SelectionsDes SET label = 'Favorite records' WHERE iddes = 0 AND langid = 'fin';
UPDATE SelectionsDes SET label = 'Fiches favorites' WHERE iddes = 0 AND langid = 'fre';
UPDATE SelectionsDes SET label = 'Favorite records' WHERE iddes = 0 AND langid = 'geo';
UPDATE SelectionsDes SET label = N'Favorisierte Datensätze' WHERE iddes = 0 AND langid = 'ger';
UPDATE SelectionsDes SET label = 'Favorite records' WHERE iddes = 0 AND langid = 'ita';
UPDATE SelectionsDes SET label = 'Favorite records' WHERE iddes = 0 AND langid = 'nor';
UPDATE SelectionsDes SET label = 'Favorite records' WHERE iddes = 0 AND langid = 'pol';
UPDATE SelectionsDes SET label = 'Registros favoritos' WHERE iddes = 0 AND langid = 'por';
UPDATE SelectionsDes SET label = 'Favorite records' WHERE iddes = 0 AND langid = 'rum';
UPDATE SelectionsDes SET label = 'Favorite records' WHERE iddes = 0 AND langid = 'rus';
UPDATE SelectionsDes SET label = 'Favorite records [SK]' WHERE iddes = 0 AND langid = 'slo';
UPDATE SelectionsDes SET label = 'Registros favoritos' WHERE iddes = 0 AND langid = 'spa';
UPDATE SelectionsDes SET label = 'Favoritposter' WHERE iddes = 0 AND langid = 'swe';
UPDATE SelectionsDes SET label = 'Favorite records' WHERE iddes = 0 AND langid = 'tur';
UPDATE SelectionsDes SET label = 'Favorite records' WHERE iddes = 0 AND langid = 'ukr';
UPDATE SelectionsDes SET label = 'Favorite records' WHERE iddes = 0 AND langid = 'vie';
UPDATE SelectionsDes SET label = 'Hoff gofnodion' WHERE iddes = 0 AND langid = 'wel';

UPDATE Settings SET value='4.4.13' WHERE name='system/platform/version';
UPDATE Settings SET value='0' WHERE name='system/platform/subVersion';
