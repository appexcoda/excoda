package app.excoda.data.updates

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.PackageManager.PackageInfoFlags
import android.os.Build.VERSION.SDK_INT
import android.os.Build.VERSION_CODES.TIRAMISU
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

interface InstalledVersion {
    suspend fun versionName(): String?
}

class PackageManagerVersion(private val context: Context) : InstalledVersion {

    override suspend fun versionName(): String? = withContext(Dispatchers.IO) {
        runCatching { context.packageManager.packageInfoOf(context.packageName).versionName }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
    }
}

@Suppress("DEPRECATION")
private fun PackageManager.packageInfoOf(packageName: String): PackageInfo = if (SDK_INT >= TIRAMISU) {
    getPackageInfo(packageName, PackageInfoFlags.of(0L))
} else {
    getPackageInfo(packageName, 0)
}
