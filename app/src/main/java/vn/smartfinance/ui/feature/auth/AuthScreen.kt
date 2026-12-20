package vn.smartfinance.ui.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import vn.smartfinance.domain.auth.AccountPolicy
import vn.smartfinance.ui.components.restartApp

/**
 * Màn hình duy nhất khi chưa đăng nhập (D99). Đăng nhập/đăng ký thành công ⇒ khởi động lại app
 * để mở CSDL riêng của tài khoản.
 */
@Composable
fun AuthScreen(viewModel: AuthViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(state.signedIn) { if (state.signedIn) context.restartApp() }
    Box(Modifier.fillMaxSize().safeDrawingPadding().imePadding(), contentAlignment = Alignment.Center) {
        if (state.loading || state.signedIn) {
            CircularProgressIndicator()
        } else {
            AuthForm(state, viewModel)
        }
    }
}

@Composable
private fun AuthForm(state: AuthUiState, viewModel: AuthViewModel) {
    val register = state.mode == AuthMode.REGISTER
    Column(
        Modifier.widthIn(max = 420.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Smart Finance", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
        Text(
            if (register) "Tạo tài khoản — mỗi tài khoản có dữ liệu riêng" else "Đăng nhập để dùng ứng dụng",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
        )
        OutlinedTextField(
            value = state.username, onValueChange = viewModel::setUsername, label = { Text("Tên đăng nhập") },
            singleLine = true, enabled = !state.busy, modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Next),
        )
        SecretField(state.password, "Mật khẩu", !state.busy, if (register) ImeAction.Next else ImeAction.Done, viewModel::setPassword, viewModel::submit)
        if (register) {
            SecretField(state.confirm, "Nhập lại mật khẩu", !state.busy, ImeAction.Done, viewModel::setConfirm, viewModel::submit)
            Hint("Mật khẩu tối thiểu ${AccountPolicy.MIN_PASSWORD} ký tự. Mật khẩu không khôi phục được — hãy ghi nhớ và bật đồng bộ Google Drive.")
            if (state.unclaimedData) Hint("Dữ liệu đang có trên máy sẽ thuộc về tài khoản này.")
        }
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
        Button(onClick = viewModel::submit, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) {
            if (state.busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text(if (register) "Đăng ký" else "Đăng nhập")
        }
        TextButton(onClick = { viewModel.switchMode(if (register) AuthMode.LOGIN else AuthMode.REGISTER) }, enabled = !state.busy) {
            Text(if (register) "Đã có tài khoản? Đăng nhập" else "Chưa có tài khoản? Đăng ký")
        }
    }
}

@Composable
private fun SecretField(value: String, label: String, enabled: Boolean, ime: ImeAction, onChange: (String) -> Unit, onDone: () -> Unit) {
    var visible by rememberSaveable { mutableStateOf(false) }
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) }, singleLine = true, enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ime),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        trailingIcon = { TextButton(onClick = { visible = !visible }) { Text(if (visible) "Ẩn" else "Hiện") } },
    )
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth())
}
