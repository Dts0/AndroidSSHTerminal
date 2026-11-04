package com.sshtool.ssh

/** Protocol boundary for installing an already complete upload without replacing any target. */
internal interface PreparedUploadDestination {
    fun inspect(): RemoteFileEntry?
    fun installNoReplace()
}

internal fun commitPreparedUpload(destination: PreparedUploadDestination, ensureActive: () -> Unit) {
    destination.inspect()?.let { throw RemoteDestinationConflict(it) }
    ensureActive()
    try {
        destination.installNoReplace()
    } catch (failure: Exception) {
        // A file may have appeared after inspect(). A standard no-replace rename leaves it intact.
        destination.inspect()?.let { throw RemoteDestinationConflict(it) }
        throw failure
    }
}
