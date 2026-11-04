package com.sshtool.ssh

/** JSch glob-enabled APIs require quoting even when the file name is completely legal on the server.
 * Do not use this for realpath(), which takes a literal path already. */
internal fun quoteSftpPath(path: String): String = buildString {
    for (character in path) {
        if (character == '\\' || character == '*' || character == '?') append('\\')
        append(character)
    }
}

internal class RemoteDestinationConflict(val existing: RemoteFileEntry) : Exception("Remote destination changed")
