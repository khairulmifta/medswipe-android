package com.medswipe.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        QuestionEntity::class,
        QuestionMediaEntity::class,
        CategoryEntity::class,
        QuizSessionEntity::class,
        SessionQuestionEntity::class,
        AnswerAttemptEntity::class,
        ImportMetaEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class MedSwipeDatabase : RoomDatabase() {
    abstract fun questionDao(): QuestionDao
    abstract fun sessionDao(): SessionDao
    abstract fun attemptDao(): AttemptDao
    abstract fun metaDao(): MetaDao

    companion object {
        /**
         * v1 -> v2 only adds nullable-by-default metadata columns. Existing questions,
         * sessions and attempts are preserved; no destructive migration is allowed.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE questions ADD COLUMN highlightTermsJson TEXT NOT NULL DEFAULT '[]'")
                db.execSQL("ALTER TABLE questions ADD COLUMN contentBlocksJson TEXT NOT NULL DEFAULT '[]'")
                db.execSQL("ALTER TABLE questions ADD COLUMN clinicalDataJson TEXT NOT NULL DEFAULT '[]'")
                db.execSQL("ALTER TABLE question_media ADD COLUMN role TEXT NOT NULL DEFAULT 'UNCLASSIFIED'")
                db.execSQL("ALTER TABLE question_media ADD COLUMN displayPhase TEXT NOT NULL DEFAULT 'HIDDEN_UNTIL_CLASSIFIED'")
            }
        }

        /** Every migration, in order. Never add fallbackToDestructiveMigration: history must survive. */
        val ALL_MIGRATIONS = arrayOf<Migration>(MIGRATION_1_2)

        fun create(context: Context): MedSwipeDatabase =
            Room.databaseBuilder(context, MedSwipeDatabase::class.java, "medswipe.db")
                .addMigrations(*ALL_MIGRATIONS)
                .build()
    }
}
