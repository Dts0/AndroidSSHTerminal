package com.sshtool.ui.filetransfer

import java.util.Locale
import org.junit.Assert.*
import org.junit.Test

class CreateDownloadDocumentTest {
    private val types = mapOf(
        "txt" to "text/plain",
        "pdf" to "application/pdf",
        "zip" to "application/zip",
        "apk" to "application/vnd.android.package-archive",
        "gz" to "application/gzip",
        "jpg" to "image/jpeg"
    )

    @Test fun knownExtensionsUseTheirOwnMimeTypeInsteadOfGenericBinary() {
        for ((extension, mimeType) in types) {
            assertEquals(mimeType, downloadDocumentMimeType("report.$extension", types::get))
        }
    }

    @Test fun lastExtensionAndFileNameCharactersAreHandledLiterally() {
        assertEquals("application/gzip", downloadDocumentMimeType("archive.tar.gz", types::get))
        assertEquals("text/plain", downloadDocumentMimeType("report (1).txt", types::get))
        assertEquals("application/pdf", downloadDocumentMimeType("报告 ?#%.pdf", types::get))
        assertEquals("image/jpeg", downloadDocumentMimeType("photo.JPG", types::get))
    }

    @Test fun unknownAbsentAndHiddenExtensionsUseDefaultWithoutInventingAType() {
        listOf("data.unknown", "README", ".bashrc", "trailing.").forEach { name ->
            assertEquals("application/octet-stream", downloadDocumentMimeType(name, types::get))
        }
        assertEquals("application/octet-stream", downloadDocumentMimeType("data.bin") { "" })
    }

    @Test fun extensionLookupDoesNotDependOnDeviceLocale() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            assertEquals("application/zip", downloadDocumentMimeType("report.ZIP", types::get))
        } finally {
            Locale.setDefault(previous)
        }
    }
}
