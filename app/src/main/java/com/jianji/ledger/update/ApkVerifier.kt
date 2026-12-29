package com.jianji.ledger.update

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.jianji.ledger.AppInfo
import java.io.File

data class ApkIdentity(
    val packageName: String,
    val versionCode: Long,
    val versionName: String,
)

fun interface ApkInspector {
    fun inspect(apk: File): ApkIdentity?
}

class PackageManagerApkInspector(context: Context) : ApkInspector {
    private val packageManager: PackageManager = context.applicationContext.packageManager

    @Suppress("DEPRECATION")
    override fun inspect(apk: File): ApkIdentity? = try {
        val info = packageManager.getPackageArchiveInfo(apk.absolutePath, 0)
        if (info == null) {
            null
        } else {
            val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode
            } else {
                info.versionCode.toLong()
            }
            ApkIdentity(
                packageName = info.packageName,
                versionCode = versionCode,
                versionName = info.versionName ?: "",
            )
        }
    } catch (e: Exception) {
        null
    }
}

sealed interface ApkVerification {
    data object Valid : ApkVerification
    data class Invalid(val message: String) : ApkVerification
}

class ApkVerifier(
    private val inspector: ApkInspector,
    private val expectedPackage: String = AppInfo.PACKAGE_NAME,
) {
    fun verify(apk: File, expected: UpdateInfo): ApkVerification {
        if (!apk.exists() || apk.length() <= 0L) {
            return ApkVerification.Invalid("安装包无效")
        }
        val identity = try {
            inspector.inspect(apk)
        } catch (e: Exception) {
            null
        } ?: return ApkVerification.Invalid("安装包校验失败")
        if (identity.packageName != expectedPackage) {
            return ApkVerification.Invalid("安装包校验失败")
        }
        if (identity.versionName != expected.versionName) {
            return ApkVerification.Invalid("安装包版本不一致")
        }
        return ApkVerification.Valid
    }
}
