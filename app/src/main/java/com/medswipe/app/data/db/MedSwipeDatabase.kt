package com.medswipe.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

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
    version = 1,
    exportSchema = true,
)
abstract class MedSwipeDatabase : RoomDatabase() {
    abstract fun questionDao(): QuestionDao
    abstract fun sessionDao(): SessionDao
    abstract fun attemptDao(): AttemptDao
    abstract fun metaDao(): MetaDao

    companion object {
        // Schema v1. Future schema changes must ship a Migration (guideline 7.3);
        // user progress (sessions/attempts) must not be dropped silently.
        fun create(context: Context): MedSwipeDatabase =
            Room.databaseBuilder(context, MedSwipeDatabase::class.java, "medswipe.db").build()
    }
}
