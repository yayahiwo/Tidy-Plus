/**
 * Copyright 2023 Viacheslav Barkov
 */

package com.slavabarkov.tidy.data

import android.content.Context
import androidx.room.migration.Migration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.lang.reflect.Type

@Database(entities = [ImageEmbedding::class], version = 4, exportSchema = false)
abstract class ImageEmbeddingDatabase : RoomDatabase() {
    abstract fun imageEmbeddingDao(): ImageEmbeddingDao

    companion object {
        private val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.beginTransaction()
                try {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS image_embeddings_new (
                            id INTEGER NOT NULL,
                            date INTEGER NOT NULL,
                            embedding BLOB NOT NULL,
                            PRIMARY KEY(id)
                        )
                        """.trimIndent()
                    )

                    val cursor = db.query("SELECT id, date, embedding FROM image_embeddings")
                    val insert =
                        db.compileStatement("INSERT OR REPLACE INTO image_embeddings_new (id, date, embedding) VALUES (?, ?, ?)")

                    val listType: Type = object : TypeToken<FloatArray>() {}.type
                    val gson = Gson()

                    cursor.use {
                        val idIdx = it.getColumnIndexOrThrow("id")
                        val dateIdx = it.getColumnIndexOrThrow("date")
                        val embeddingIdx = it.getColumnIndexOrThrow("embedding")

                        while (it.moveToNext()) {
                            val id = it.getLong(idIdx)
                            val date = it.getLong(dateIdx)
                            val json = it.getString(embeddingIdx)

                            val floats: FloatArray = try {
                                gson.fromJson(json, listType) ?: floatArrayOf()
                            } catch (_: Exception) {
                                floatArrayOf()
                            }
                            val blob = Converters.fromFloatArray(floats)

                            insert.clearBindings()
                            insert.bindLong(1, id)
                            insert.bindLong(2, date)
                            insert.bindBlob(3, blob)
                            insert.executeInsert()
                        }
                    }

                    db.execSQL("DROP TABLE image_embeddings")
                    db.execSQL("ALTER TABLE image_embeddings_new RENAME TO image_embeddings")

                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
            }
        }

        private val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val columns = linkedMapOf<String, String>()
                db.query("PRAGMA table_info(image_embeddings)").use { cursor ->
                    val nameIndex = cursor.getColumnIndexOrThrow("name")
                    val typeIndex = cursor.getColumnIndexOrThrow("type")
                    while (cursor.moveToNext()) {
                        columns[cursor.getString(nameIndex)] = cursor.getString(typeIndex)
                    }
                }

                db.execSQL(
                    """
                    CREATE TABLE image_embeddings_v3 (
                        id INTEGER NOT NULL,
                        date INTEGER NOT NULL,
                        embedding BLOB NOT NULL,
                        ocrText TEXT,
                        ocrVersion INTEGER NOT NULL,
                        visualVersion INTEGER NOT NULL,
                        PRIMARY KEY(id)
                    )
                    """.trimIndent()
                )

                val optionalColumns = listOf("ocrText", "ocrVersion", "visualVersion")
                    .filter { columns.containsKey(it) }
                val selectColumns = (listOf("id", "date", "embedding") + optionalColumns)
                    .joinToString(", ")
                val cursor = db.query("SELECT $selectColumns FROM image_embeddings")
                val insert = db.compileStatement(
                    """
                    INSERT OR REPLACE INTO image_embeddings_v3
                    (id, date, embedding, ocrText, ocrVersion, visualVersion)
                    VALUES (?, ?, ?, ?, ?, ?)
                    """.trimIndent()
                )
                val listType: Type = object : TypeToken<FloatArray>() {}.type
                val gson = Gson()

                cursor.use {
                    val idIndex = it.getColumnIndexOrThrow("id")
                    val dateIndex = it.getColumnIndexOrThrow("date")
                    val embeddingIndex = it.getColumnIndexOrThrow("embedding")
                    val ocrTextIndex = it.getColumnIndex("ocrText")
                    val ocrVersionIndex = it.getColumnIndex("ocrVersion")
                    val visualVersionIndex = it.getColumnIndex("visualVersion")

                    while (it.moveToNext()) {
                        val embeddingWasBlob =
                            it.getType(embeddingIndex) == android.database.Cursor.FIELD_TYPE_BLOB
                        val embeddingBlob = if (embeddingWasBlob) {
                            it.getBlob(embeddingIndex)
                        } else {
                            val json = it.getString(embeddingIndex)
                            val floats = try {
                                gson.fromJson<FloatArray>(json, listType) ?: floatArrayOf()
                            } catch (_: Exception) {
                                floatArrayOf()
                            }
                            Converters.fromFloatArray(floats)
                        }

                        insert.clearBindings()
                        insert.bindLong(1, it.getLong(idIndex))
                        insert.bindLong(2, it.getLong(dateIndex))
                        insert.bindBlob(3, embeddingBlob)
                        if (ocrTextIndex >= 0 && !it.isNull(ocrTextIndex)) {
                            insert.bindString(4, it.getString(ocrTextIndex))
                        } else {
                            insert.bindNull(4)
                        }
                        insert.bindLong(
                            5,
                            if (ocrVersionIndex >= 0) it.getLong(ocrVersionIndex) else 0L,
                        )
                        val visualVersion = when {
                            !embeddingWasBlob -> 0L
                            visualVersionIndex >= 0 -> it.getLong(visualVersionIndex)
                            else -> 1L
                        }
                        insert.bindLong(6, visualVersion)
                        insert.executeInsert()
                    }
                }

                db.execSQL("DROP TABLE image_embeddings")
                db.execSQL("ALTER TABLE image_embeddings_v3 RENAME TO image_embeddings")
            }
        }

        private val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE image_embeddings ADD COLUMN ocrLanguage TEXT")
            }
        }

        @Volatile
        private var INSTANCE: ImageEmbeddingDatabase? = null

        fun getDatabase(context: Context): ImageEmbeddingDatabase {
            val tempInstance = INSTANCE
            if (tempInstance != null) return tempInstance
            synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    ImageEmbeddingDatabase::class.java,
                    "image_embedding_database"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                INSTANCE = instance
                return instance
            }
        }

        fun closeDatabase() {
            synchronized(this) {
                val db = INSTANCE ?: return
                try {
                    db.close()
                } catch (_: Exception) {
                } finally {
                    INSTANCE = null
                }
            }
        }
    }
}
