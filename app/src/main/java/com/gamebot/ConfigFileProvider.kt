package com.gamebot

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.FileNotFoundException

/**
 * يشارك ملف bot_config.json فقط عند تصدير الإعدادات، بنفس دور FileProvider
 * دون أي اعتماد على مكتبات خارجية.
 * المسار: content://<package>.fileprovider/config/bot_config.json
 */
class ConfigFileProvider : ContentProvider() {

    companion object {
        private const val SEGMENT = "bot_config.json"

        fun configUri(context: Context): Uri =
            Uri.parse("content://${context.packageName}.fileprovider/config/$SEGMENT")
    }

    override fun onCreate(): Boolean = true

    override fun getType(uri: Uri): String = "application/json"

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val ctx = context ?: throw FileNotFoundException("Provider has no context")
        if (uri.pathSegments != listOf("config", SEGMENT)) {
            throw FileNotFoundException("Unsupported URI: $uri")
        }
        val file = File(ctx.filesDir, BotConfig.CONFIG_FILE)
        if (!file.exists()) BotConfig.load(ctx).save(ctx)
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun query(
        uri: Uri, projection: Array<String>?, selection: String?,
        selectionArgs: Array<String>?, sortOrder: String?
    ): Cursor? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?): Int = 0

    override fun update(
        uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<String>?
    ): Int = 0
}
