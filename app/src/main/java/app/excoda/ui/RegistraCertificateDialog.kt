package app.excoda.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import app.excoda.R
import app.excoda.data.registra.CertificateInfo

@Composable
fun CertificateAcceptanceDialog(
    info: CertificateInfo,
    onAccept: () -> Unit,
    onReject: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AlertDialog(
        onDismissRequest = onReject,
        title = { Text(stringResource(R.string.registra_cert_title)) },
        text = {
            Column(
                modifier = modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                CertRow(stringResource(R.string.registra_cert_server), info.host)
                CertRow(stringResource(R.string.registra_cert_subject), info.subject)
                CertRow(stringResource(R.string.registra_cert_issuer), info.issuer)
                CertRow(stringResource(R.string.registra_cert_valid_from), info.validFrom)
                CertRow(stringResource(R.string.registra_cert_valid_to), info.validTo)
                CertRow(
                    stringResource(R.string.registra_cert_fingerprint),
                    info.fingerprint,
                    monospace = true,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onAccept) { Text(stringResource(R.string.registra_cert_accept)) }
        },
        dismissButton = {
            TextButton(onClick = onReject) { Text(stringResource(R.string.registra_cert_reject)) }
        },
    )
}

@Composable
private fun CertRow(label: String, value: String, monospace: Boolean = false) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = if (monospace) FontFamily.Monospace else FontFamily.Default,
            ),
        )
    }
}
