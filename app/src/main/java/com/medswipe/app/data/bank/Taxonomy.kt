package com.medswipe.app.data.bank

data class CategoryDef(val code: String, val name: String, val sortOrder: Int)

/** Initial category taxonomy from the guideline (section 3). */
object Taxonomy {
    val categories: List<CategoryDef> = listOf(
        CategoryDef("CARDIO", "Kardiologi", 1),
        CategoryDef("PULMO", "Pulmonologi", 2),
        CategoryDef("GASTRO", "Gastroenterologi-Hepatologi", 3),
        CategoryDef("NEPHRO", "Nefrologi-Hipertensi", 4),
        CategoryDef("ENDO", "Endokrin-Metabolik", 5),
        CategoryDef("HEME", "Hematologi-Onkologi Medik", 6),
        CategoryDef("INFECT", "Penyakit Infeksi dan Tropik", 7),
        CategoryDef("RHEUM", "Reumatologi", 8),
        CategoryDef("ALLERGY", "Alergi-Imunologi", 9),
        CategoryDef("GERI", "Geriatri", 10),
        CategoryDef("OTHER", "Lainnya / perlu klasifikasi", 11),
    )
    val codes: Set<String> = categories.map { it.code }.toSet()
    fun nameOf(code: String): String = categories.firstOrNull { it.code == code }?.name ?: code
}

object VerificationStatus {
    const val VERIFIED = "VERIFIED"
    const val NEEDS_REVIEW = "NEEDS_REVIEW"
    const val AMBIGUOUS = "AMBIGUOUS"
    const val SOURCE_CONFLICT = "SOURCE_CONFLICT"
    const val UNREADABLE = "UNREADABLE"
    val all = setOf(VERIFIED, NEEDS_REVIEW, AMBIGUOUS, SOURCE_CONFLICT, UNREADABLE)

    fun label(status: String): String = when (status) {
        VERIFIED -> "Terverifikasi"
        NEEDS_REVIEW -> "Perlu review"
        AMBIGUOUS -> "Ambigu"
        SOURCE_CONFLICT -> "Konflik sumber"
        UNREADABLE -> "Tidak terbaca"
        else -> status
    }
}

val OPTION_KEYS = listOf("A", "B", "C", "D", "E")
