package app.excoda.data.localnet

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton

fun interface LocalNetworkAccess {
    fun granted(): Boolean
}

@Module
@InstallIn(SingletonComponent::class)
interface LocalNetworkModule {
    @Binds
    @Singleton
    fun bindLocalNetworkAccess(impl: AndroidLocalNetworkAccess): LocalNetworkAccess
}

@Singleton
class AndroidLocalNetworkAccess @Inject constructor(@ApplicationContext private val context: Context) :
    LocalNetworkAccess {

    override fun granted(): Boolean = belowApi37() || ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_LOCAL_NETWORK,
    ) == PackageManager.PERMISSION_GRANTED

    private fun belowApi37(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.CINNAMON_BUN
}
