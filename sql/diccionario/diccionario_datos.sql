-- RedDonantes · Diccionario de datos generado desde el catálogo de PostgreSQL
-- Una fila por tabla/vista (columna = NULL) y una por columna, con tipo, nulos, predeterminado,
-- identidad, restricciones, índices y la descripción de COMMENT ON. falta_descripcion marca lo pendiente.
-- Exportar a CSV con psql:
--   \copy (SELECT * FROM ...) TO 'docs/datos/diccionario.csv' CSV HEADER
-- o ejecutar este archivo con:  psql "$BD_URL_MIGRACION" -A -F ',' --csv -f sql/diccionario/diccionario_datos.sql

WITH objetos AS (
    SELECT c.oid, n.nspname AS esquema, c.relname AS objeto,
           CASE c.relkind WHEN 'r' THEN 'tabla' WHEN 'p' THEN 'tabla' WHEN 'v' THEN 'vista' END AS tipo_objeto
    FROM pg_catalog.pg_class AS c
    JOIN pg_catalog.pg_namespace AS n ON n.oid = c.relnamespace
    WHERE n.nspname = 'banco_sangre' AND c.relkind IN ('r', 'p', 'v')
),
restricciones AS (
    SELECT con.conrelid AS oid, a.attnum,
           string_agg(con.conname || ' (' ||
                      CASE con.contype WHEN 'p' THEN 'PK' WHEN 'u' THEN 'UNIQUE' WHEN 'f' THEN 'FK'
                                       WHEN 'c' THEN 'CHECK' ELSE con.contype::text END || ')',
                      ', ' ORDER BY con.conname) AS restricciones
    FROM pg_catalog.pg_constraint AS con
    CROSS JOIN LATERAL unnest(con.conkey) AS k (attnum)
    JOIN pg_catalog.pg_attribute AS a ON a.attrelid = con.conrelid AND a.attnum = k.attnum
    GROUP BY con.conrelid, a.attnum
),
indices AS (
    SELECT i.indrelid AS oid, k.attnum,
           string_agg(ic.relname, ', ' ORDER BY ic.relname) AS indices
    FROM pg_catalog.pg_index AS i
    JOIN pg_catalog.pg_class AS ic ON ic.oid = i.indexrelid
    CROSS JOIN LATERAL unnest(i.indkey::smallint[]) AS k (attnum)
    WHERE k.attnum > 0
    GROUP BY i.indrelid, k.attnum
)
SELECT o.esquema, o.tipo_objeto, o.objeto, NULL::name AS columna, 0 AS posicion,
       NULL::text AS tipo_dato, NULL::boolean AS admite_nulos, NULL::text AS predeterminado,
       NULL::text AS identidad, NULL::text AS restricciones, NULL::text AS indices,
       pg_catalog.obj_description(o.oid, 'pg_class') AS descripcion,
       pg_catalog.obj_description(o.oid, 'pg_class') IS NULL AS falta_descripcion
FROM objetos AS o
UNION ALL
SELECT o.esquema, o.tipo_objeto, o.objeto, a.attname, a.attnum,
       pg_catalog.format_type(a.atttypid, a.atttypmod),
       NOT a.attnotnull,
       pg_catalog.pg_get_expr(ad.adbin, ad.adrelid),
       CASE a.attidentity WHEN 'a' THEN 'ALWAYS' WHEN 'd' THEN 'BY DEFAULT' END,
       r.restricciones,
       ix.indices,
       pg_catalog.col_description(o.oid, a.attnum),
       pg_catalog.col_description(o.oid, a.attnum) IS NULL
FROM objetos AS o
JOIN pg_catalog.pg_attribute AS a ON a.attrelid = o.oid AND a.attnum > 0 AND NOT a.attisdropped
LEFT JOIN pg_catalog.pg_attrdef AS ad ON ad.adrelid = o.oid AND ad.adnum = a.attnum
LEFT JOIN restricciones AS r ON r.oid = o.oid AND r.attnum = a.attnum
LEFT JOIN indices AS ix ON ix.oid = o.oid AND ix.attnum = a.attnum
ORDER BY esquema, objeto, posicion;
