package com.medswipe.app

import com.medswipe.app.data.bank.BankFile
import com.medswipe.app.data.bank.BankJson
import com.medswipe.app.data.bank.DirectoryBankSource
import com.medswipe.app.data.bank.STAGING_BANK_PATH
import com.medswipe.app.data.bank.VERIFIED_BANK_PATH
import java.io.File

/** Locates the repository data/ folder (single source of truth for the bank). */
object TestData {
    val dataDir: File by lazy {
        System.getProperty("medswipe.dataDir")?.let(::File)?.takeIf { it.isDirectory }
            ?: generateSequence(File(System.getProperty("user.dir")).absoluteFile) { it.parentFile }
                .map { File(it, "data") }
                .first { File(it, VERIFIED_BANK_PATH).isFile }
    }
    val source by lazy { DirectoryBankSource(dataDir) }
    val verified: BankFile by lazy { BankJson.parse(File(dataDir, VERIFIED_BANK_PATH).readText()) }
    val staging: BankFile by lazy { BankJson.parse(File(dataDir, STAGING_BANK_PATH).readText()) }
}
