-- Gnos SQL Server translation of v4411/migrate-default.sql for https://github.com/mapdojo/Gnos/issues/567
UPDATE settings_ui
SET configuration = REPLACE(CONVERT(nvarchar(max), configuration) COLLATE Latin1_General_BIN2,
    N'"gn-recordview-manage-menu"', N'"gn-recordview-manage-menu","gn-recordview-download-menu"')
WHERE CONVERT(nvarchar(max), configuration) COLLATE Latin1_General_BIN2 LIKE N'%"gn-recordview-manage-menu"%'
  AND CONVERT(nvarchar(max), configuration) COLLATE Latin1_General_BIN2 NOT LIKE N'%"gn-recordview-download-menu"%';

UPDATE Settings SET value='4.4.11' WHERE name='system/platform/version';
UPDATE Settings SET value='0' WHERE name='system/platform/subVersion';
