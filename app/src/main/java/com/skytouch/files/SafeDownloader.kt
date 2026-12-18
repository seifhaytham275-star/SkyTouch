package com.skytouch.files

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment

class SafeDownloader(private val context: Context) {
    private val allowed = setOf("pdf", "txt", "csv", "doc", "docx", "xlsx", "pptx", "png", "jpg", "jpeg", "mp3", "mp4")

    fun enqueue(rawUrl: String): Long {
        val uri = Uri.parse(rawUrl.trim())
        require(uri.scheme == "https" && !uri.host.isNullOrBlank()) { "Only HTTPS downloads are allowed." }
        val ext = uri.lastPathSegment.orEmpty().substringAfterLast('.', "").lowercase()
        require(ext in allowed) { "This file type is blocked for safety. Allowed: PDF, Office documents, text, images, audio and video." }
        val request = DownloadManager.Request(uri)
            .setTitle(uri.lastPathSegment ?: "SkyTouch download")
            .setDescription("Downloaded by SkyTouch at your request")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(false)
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, uri.lastPathSegment)
        return (context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
    }
}