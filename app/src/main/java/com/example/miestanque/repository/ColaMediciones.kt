package com.example.miestanque.repository

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.example.miestanque.model.OrigenEstanque
import java.util.UUID

internal data class RegistroPendiente(
    val destino: String,
    val captura: Long,
    val json: String,
    val id: String = UUID.randomUUID().toString()
)

internal class ColaMediciones(contexto: Context, nombre: String = "mediciones_pendientes.db") :
    SQLiteOpenHelper(contexto, nombre, null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE pendientes (
                id TEXT PRIMARY KEY, uid TEXT NOT NULL, origen TEXT NOT NULL,
                destino TEXT NOT NULL, captura INTEGER NOT NULL, json TEXT NOT NULL
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX pendientes_cuenta ON pendientes (uid, origen, captura)")
    }

    override fun onUpgrade(db: SQLiteDatabase, anterior: Int, nuevo: Int) = Unit

    fun guardar(uid: String, origen: OrigenEstanque, registros: List<RegistroPendiente>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            for (registro in registros) {
                db.insertOrThrow("pendientes", null, ContentValues().apply {
                    put("id", registro.id)
                    put("uid", uid)
                    put("origen", origen.name)
                    put("destino", registro.destino)
                    put("captura", registro.captura)
                    put("json", registro.json)
                })
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun consultar(uid: String, origen: OrigenEstanque, recientes: Boolean): List<RegistroPendiente> =
        readableDatabase.query(
            "pendientes", arrayOf("destino", "captura", "json", "id"), "uid=? AND origen=?",
            arrayOf(uid, origen.name), null, null, if (recientes) "captura DESC" else "captura ASC", "50"
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(RegistroPendiente(cursor.getString(0), cursor.getLong(1), cursor.getString(2), cursor.getString(3)))
                }
            }
        }

    fun quitar(uid: String, id: String) {
        writableDatabase.delete("pendientes", "uid=? AND id=?", arrayOf(uid, id))
    }
}
