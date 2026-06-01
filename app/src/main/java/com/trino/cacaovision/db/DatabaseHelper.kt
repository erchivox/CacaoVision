package com.trino.cacaovision.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class DatabaseHelper(context: Context) :
    SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    companion object {
        const val DB_NAME    = "cacaovision.db"
        const val DB_VERSION = 1

        // ── Proveedor ─────────────────────────────────────────────────────────
        const val TABLE_PROVEEDOR       = "Proveedor"
        const val COL_PROV_ID           = "id_proveedor"
        const val COL_PROV_NOMBRE       = "nombre"
        const val COL_PROV_CONTACTO     = "contacto"
        const val COL_PROV_FECHA_REG    = "fecha_registro"

        // ── Muestra_Cacao ─────────────────────────────────────────────────────
        const val TABLE_MUESTRA         = "Muestra_Cacao"
        const val COL_MUESTRA_ID        = "id_registro"
        const val COL_MUESTRA_PROV_FK   = "id_proveedor"
        const val COL_MUESTRA_TIPO      = "tipo_cacao"       // "superficial" | "corte"
        const val COL_MUESTRA_PESO      = "peso_kg"
        const val COL_MUESTRA_FECHA     = "fecha"

        // ── Resultado_IA ──────────────────────────────────────────────────────
        const val TABLE_RESULTADO       = "Resultado_IA"
        const val COL_RES_ID            = "id_resultado"
        const val COL_RES_MUESTRA_FK    = "id_registro"
        const val COL_RES_PCT_PRIMERA   = "porcentaje_primera"
        const val COL_RES_PCT_SEGUNDA   = "porcentaje_segunda"
        const val COL_RES_PCT_MOHO      = "porcentaje_moho"
        const val COL_RES_PCT_INSECTOS  = "porcentaje_insectos"
        const val COL_RES_CALIDAD_FINAL = "calidad_final"
        const val COL_RES_IMG_EXTERNA   = "img_externa_path"
        const val COL_RES_IMG_CORTE     = "img_corte_path"
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE $TABLE_PROVEEDOR (
                $COL_PROV_ID        INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_PROV_NOMBRE    TEXT    NOT NULL,
                $COL_PROV_CONTACTO  TEXT,
                $COL_PROV_FECHA_REG DATETIME DEFAULT (datetime('now','localtime'))
            )
        """.trimIndent())

        db.execSQL("""
            CREATE TABLE $TABLE_MUESTRA (
                $COL_MUESTRA_ID      INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_MUESTRA_PROV_FK INTEGER REFERENCES $TABLE_PROVEEDOR($COL_PROV_ID),
                $COL_MUESTRA_TIPO    TEXT    NOT NULL,
                $COL_MUESTRA_PESO    REAL,
                $COL_MUESTRA_FECHA   DATETIME DEFAULT (datetime('now','localtime'))
            )
        """.trimIndent())

        db.execSQL("""
            CREATE TABLE $TABLE_RESULTADO (
                $COL_RES_ID            INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_RES_MUESTRA_FK    INTEGER REFERENCES $TABLE_MUESTRA($COL_MUESTRA_ID),
                $COL_RES_PCT_PRIMERA   REAL DEFAULT 0,
                $COL_RES_PCT_SEGUNDA   REAL DEFAULT 0,
                $COL_RES_PCT_MOHO      REAL DEFAULT 0,
                $COL_RES_PCT_INSECTOS  REAL DEFAULT 0,
                $COL_RES_CALIDAD_FINAL REAL DEFAULT 0,
                $COL_RES_IMG_EXTERNA   TEXT,
                $COL_RES_IMG_CORTE     TEXT
            )
        """.trimIndent())
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS $TABLE_RESULTADO")
        db.execSQL("DROP TABLE IF EXISTS $TABLE_MUESTRA")
        db.execSQL("DROP TABLE IF EXISTS $TABLE_PROVEEDOR")
        onCreate(db)
    }
}