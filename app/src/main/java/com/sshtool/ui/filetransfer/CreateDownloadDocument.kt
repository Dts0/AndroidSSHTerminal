package com.sshtool.ui.filetransfer

import android.content.Context
import android.content.Intent
import android.webkit.MimeTypeMap
import androidx.activity.result.contract.ActivityResultContracts
import java.util.Locale

/** A per-file Save as request whose MIME type agrees with the suggested extension. */
internal class CreateDownloadDocument : ActivityResultContracts.CreateDocument(DEFAULT_DOWNLOAD_MIME_TYPE) {
    override fun createIntent(context: Context, input: String): Intent =
        super.createIntent(context, input).setType(downloadDocumentMimeType(input) { extension ->
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
        })
}

private const val DEFAULT_DOWNLOAD_MIME_TYPE = "application/octet-stream"

internal fun downloadDocumentMimeType(fileName: String, lookup: (String) -> String?): String {
    val dot = fileName.lastIndexOf('.')
    if (dot <= 0 || dot == fileName.lastIndex) return DEFAULT_DOWNLOAD_MIME_TYPE
    val extension = fileName.substring(dot + 1).lowercase(Locale.ROOT)
    // Using octet-stream for a known extension makes Android treat the extension as part
    // of the stem, producing report.txt (1) instead of report (1).txt on a name conflict.
    return lookup(extension)?.takeIf { it.isNotBlank() } ?: DEFAULT_DOWNLOAD_MIME_TYPE
}
