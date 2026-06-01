package com.trino.cacaovision.db

import android.content.ContentValues
import android.content.Context

class CacaoDao(context: Context) {

    private val db = DatabaseHelper(context).writableDatabase

    // ── Proveedor ─────────────────────────────────────────────────────────────

    /** Inserta o recupera un proveedor por nombre (evita duplicados). */
    fun upsertProveedor(nombre: String, contacto: String = ""): Long {
        val existing = db.rawQuery(
            "SELECT ${DatabaseHelper.COL_PROV_ID} FROM ${DatabaseHelper.TABLE_PROVEEDOR} WHERE ${DatabaseHelper.COL_PROV_NOMBRE}=?",
            arrayOf(nombre)
        )
        if (existing.moveToFirst()) {
            val id = existing.getLong(0)
            existing.close()
            return id
        }
        existing.close()
        val cv = ContentValues().apply {
            put(DatabaseHelper.COL_PROV_NOMBRE,   nombre)
            put(DatabaseHelper.COL_PROV_CONTACTO, contacto)
        }
        return db.insert(DatabaseHelper.TABLE_PROVEEDOR, null, cv)
    }

    fun getAllProveedores(): List<Proveedor> {
        val list = mutableListOf<Proveedor>()
        val c = db.rawQuery("SELECT * FROM ${DatabaseHelper.TABLE_PROVEEDOR} ORDER BY ${DatabaseHelper.COL_PROV_NOMBRE}", null)
        while (c.moveToNext()) {
            list.add(Proveedor(
                id           = c.getLong(c.getColumnIndexOrThrow(DatabaseHelper.COL_PROV_ID)),
                nombre       = c.getString(c.getColumnIndexOrThrow(DatabaseHelper.COL_PROV_NOMBRE)),
                contacto     = c.getString(c.getColumnIndexOrThrow(DatabaseHelper.COL_PROV_CONTACTO)) ?: "",
                fechaRegistro= c.getString(c.getColumnIndexOrThrow(DatabaseHelper.COL_PROV_FECHA_REG)) ?: ""
            ))
        }
        c.close()
        return list
    }

    // ── Muestra_Cacao ─────────────────────────────────────────────────────────

    fun insertMuestra(muestra: MuestraCacao): Long {
        val cv = ContentValues().apply {
            put(DatabaseHelper.COL_MUESTRA_PROV_FK, muestra.idProveedor)
            put(DatabaseHelper.COL_MUESTRA_TIPO,    muestra.tipoCacao)
            put(DatabaseHelper.COL_MUESTRA_PESO,    muestra.pesoKg)
        }
        return db.insert(DatabaseHelper.TABLE_MUESTRA, null, cv)
    }

    // ── Resultado_IA ──────────────────────────────────────────────────────────

    fun insertResultado(res: ResultadoIA): Long {
        val cv = ContentValues().apply {
            put(DatabaseHelper.COL_RES_MUESTRA_FK,    res.idRegistro)
            put(DatabaseHelper.COL_RES_PCT_PRIMERA,   res.porcentajePrimera)
            put(DatabaseHelper.COL_RES_PCT_SEGUNDA,   res.porcentajeSegunda)
            put(DatabaseHelper.COL_RES_PCT_MOHO,      res.porcentajeMoho)
            put(DatabaseHelper.COL_RES_PCT_INSECTOS,  res.porcentajeInsectos)
            put(DatabaseHelper.COL_RES_CALIDAD_FINAL, res.calidadFinal)
            put(DatabaseHelper.COL_RES_IMG_EXTERNA,   res.imgExternaPath)
            put(DatabaseHelper.COL_RES_IMG_CORTE,     res.imgCortePath)
        }
        return db.insert(DatabaseHelper.TABLE_RESULTADO, null, cv)
    }

    // ── Historial (JOIN) ──────────────────────────────────────────────────────

    fun getHistorial(): List<HistorialItem> {
        val list = mutableListOf<HistorialItem>()
        val query = """
            SELECT
                r.${DatabaseHelper.COL_RES_ID},
                m.${DatabaseHelper.COL_MUESTRA_ID},
                p.${DatabaseHelper.COL_PROV_NOMBRE},
                m.${DatabaseHelper.COL_MUESTRA_TIPO},
                m.${DatabaseHelper.COL_MUESTRA_PESO},
                m.${DatabaseHelper.COL_MUESTRA_FECHA},
                r.${DatabaseHelper.COL_RES_PCT_PRIMERA},
                r.${DatabaseHelper.COL_RES_PCT_SEGUNDA},
                r.${DatabaseHelper.COL_RES_PCT_MOHO},
                r.${DatabaseHelper.COL_RES_PCT_INSECTOS},
                r.${DatabaseHelper.COL_RES_CALIDAD_FINAL},
                r.${DatabaseHelper.COL_RES_IMG_EXTERNA},
                r.${DatabaseHelper.COL_RES_IMG_CORTE}
            FROM ${DatabaseHelper.TABLE_RESULTADO} r
            JOIN ${DatabaseHelper.TABLE_MUESTRA}   m ON r.${DatabaseHelper.COL_RES_MUESTRA_FK} = m.${DatabaseHelper.COL_MUESTRA_ID}
            JOIN ${DatabaseHelper.TABLE_PROVEEDOR} p ON m.${DatabaseHelper.COL_MUESTRA_PROV_FK} = p.${DatabaseHelper.COL_PROV_ID}
            ORDER BY m.${DatabaseHelper.COL_MUESTRA_FECHA} DESC
        """.trimIndent()

        val c = db.rawQuery(query, null)
        while (c.moveToNext()) {
            list.add(HistorialItem(
                idResultado        = c.getLong(0),
                idRegistro         = c.getLong(1),
                nombreProveedor    = c.getString(2) ?: "",
                tipoCacao          = c.getString(3) ?: "",
                pesoKg             = c.getFloat(4),
                fecha              = c.getString(5) ?: "",
                porcentajePrimera  = c.getFloat(6),
                porcentajeSegunda  = c.getFloat(7),
                porcentajeMoho     = c.getFloat(8),
                porcentajeInsectos = c.getFloat(9),
                calidadFinal       = c.getFloat(10),
                imgExternaPath     = c.getString(11),
                imgCortePath       = c.getString(12)
            ))
        }
        c.close()
        return list
    }

    fun deleteHistorialItem(idResultado: Long) {
        db.delete(
            DatabaseHelper.TABLE_RESULTADO,
            "${DatabaseHelper.COL_RES_ID}=?",
            arrayOf(idResultado.toString())
        )
    }

    /** Verifica si un proveedor tiene alguna muestra registrada */
    fun proveedorTieneHistorial(idProveedor: Long): Boolean {
        val c = db.rawQuery(
            "SELECT COUNT(*) FROM ${ DatabaseHelper.TABLE_MUESTRA} WHERE ${DatabaseHelper.COL_MUESTRA_PROV_FK}=?",
            arrayOf(idProveedor.toString())
        )
        val count = if (c.moveToFirst()) c.getInt(0) else 0
        c.close()
        return count > 0
    }

    /** Elimina un proveedor por ID (solo si no tiene historial) */
    fun deleteProveedor(idProveedor: Long) {
        db.delete(
            DatabaseHelper.TABLE_PROVEEDOR,
            "${DatabaseHelper.COL_PROV_ID}=?",
            arrayOf(idProveedor.toString())
        )
    }
}