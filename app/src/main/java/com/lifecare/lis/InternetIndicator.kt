package com.lifecare.lis

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private enum class InternetStatus { CHECKING, ONLINE, OFFLINE }

@Composable
fun InternetIndicator(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var status by remember { mutableStateOf(InternetStatus.CHECKING) }
    DisposableEffect(context) {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val handler = Handler(Looper.getMainLooper())
        var active = true
        fun refresh() {
            handler.post {
                if (active) {
                    val network = manager.activeNetwork
                    val capabilities = network?.let { manager.getNetworkCapabilities(it) }
                    status = if (capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true &&
                        capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) InternetStatus.ONLINE else InternetStatus.OFFLINE
                }
            }
        }
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = refresh()
            override fun onLost(network: Network) = refresh()
            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) = refresh()
        }
        try { manager.registerDefaultNetworkCallback(callback); refresh() } catch (_: SecurityException) { status = InternetStatus.CHECKING }
        onDispose { active = false; try { manager.unregisterNetworkCallback(callback) } catch (_: IllegalArgumentException) {} }
    }
    val (label, foreground, background) = when (status) {
        InternetStatus.ONLINE -> Triple("Internet online", Color(0xFF166534), Color(0xFFDCFCE7))
        InternetStatus.OFFLINE -> Triple("No internet", Color(0xFF9A3412), Color(0xFFFFEDD5))
        InternetStatus.CHECKING -> Triple("Checking internet", Color(0xFF475569), Color(0xFFF1F5F9))
    }
    Row(modifier.background(background, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(7.dp).background(foreground, CircleShape))
        Text(label, color = foreground, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
    }
}
