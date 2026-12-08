package dev.grana

import android.app.Activity
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Digital, rosto ou a senha do celular; sem nenhum cadastrado, cai em [falhou] com a mensagem do sistema. */
fun autenticar(a: Activity, titulo: String, ok: () -> Unit, falhou: () -> Unit) {
    val b = BiometricPrompt.Builder(a).setTitle(titulo)
    if (Build.VERSION.SDK_INT >= 30) {
        b.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
    } else {
        @Suppress("DEPRECATION")
        b.setDeviceCredentialAllowed(true)
    }
    b.build().authenticate(
        CancellationSignal(), a.mainExecutor,
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(r: BiometricPrompt.AuthenticationResult) = ok()
            override fun onAuthenticationError(codigo: Int, msg: CharSequence) {
                if (codigo != BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED && codigo != BiometricPrompt.BIOMETRIC_ERROR_CANCELED) {
                    Toast.makeText(a, msg, Toast.LENGTH_LONG).show()
                }
                falhou()
            }
        },
    )
}

@Composable
fun Bloqueio(desbloquear: () -> Unit) = Column(
    Modifier.fillMaxSize().background(Cor.Verde).systemBarsPadding().padding(32.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = spacedBy(24.dp, Alignment.CenterVertically),
) {
    BasicText(
        buildAnnotatedString { append("grana"); withStyle(SpanStyle(color = Cor.Lima)) { append(".") } },
        style = TextStyle(fontFamily = Grotesk, fontWeight = FontWeight.Bold, fontSize = 44.sp, color = Color.White),
    )
    Icone(Icones.cadeado, Cor.Lima, descricao = "Bloqueado")
    Box(
        Modifier.height(48.dp).clip(RoundedCornerShape(24.dp)).background(Cor.Lima)
            .clickable(role = Role.Button, onClick = desbloquear).padding(horizontal = 28.dp),
        contentAlignment = Alignment.Center,
    ) { T("Desbloquear", 15, FontWeight.SemiBold, Cor.Verde) }
}
