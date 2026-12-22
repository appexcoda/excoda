package app.excoda.ui.registra

import android.content.Context
import app.excoda.R
import app.excoda.data.registra.RegistraFailureReason

fun failureText(context: Context, reason: RegistraFailureReason, detail: String?): String = when (reason) {
    RegistraFailureReason.UNREACHABLE -> context.getString(R.string.registra_reason_unreachable)

    RegistraFailureReason.REFUSED -> context.getString(R.string.registra_reason_refused)

    RegistraFailureReason.TIMEOUT -> context.getString(R.string.registra_reason_timeout)

    RegistraFailureReason.TLS -> context.getString(R.string.registra_reason_tls)

    RegistraFailureReason.REJECTED -> context.getString(R.string.registra_reason_rejected)

    RegistraFailureReason.LOCAL -> context.getString(R.string.registra_reason_local)

    RegistraFailureReason.LOCAL_NETWORK_NOT_GRANTED ->
        context.getString(R.string.registra_reason_local_network_not_granted)

    RegistraFailureReason.SERVER -> detail?.takeIf { it.isNotBlank() }
        ?: context.getString(R.string.registra_reason_unknown)

    RegistraFailureReason.NOT_CONFIGURED -> context.getString(R.string.registra_check_not_configured)
}
