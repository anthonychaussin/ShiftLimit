package com.anthony.huitheures.alerts

import android.app.NotificationManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.anthony.huitheures.R

class WorkAlertActivity : ComponentActivity() {
    private var alert by mutableStateOf(AlertContent("Alerte ShiftLimit", "", -1))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.statusBarColor = android.graphics.Color.rgb(47, 91, 255)
        window.navigationBarColor = android.graphics.Color.rgb(47, 91, 255)
        readAlert(intent)
        setContent {
            Column(
                modifier = Modifier.fillMaxSize().background(Color(0xFF2F5BFF))
                    .safeDrawingPadding().padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.size(160.dp))
                Spacer(Modifier.height(40.dp))
                Text("SHIFTLIMIT", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(16.dp))
                Text(alert.title, color = Color.White, fontSize = 32.sp,
                    fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Spacer(Modifier.height(16.dp))
                Text(alert.body, color = Color.White, fontSize = 20.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(48.dp))
                Button(onClick = {
                    if (alert.notificationId >= 0)
                        AlertReminderScheduler(this@WorkAlertActivity).cancelIf(alert.notificationId)
                    if (alert.notificationId >= 0)
                        getSystemService(NotificationManager::class.java).cancel(alert.notificationId)
                    finish()
                }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White, contentColor = Color(0xFF2F5BFF))) {
                    Text("J’AI COMPRIS", fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readAlert(intent)
    }

    private fun readAlert(intent: Intent) {
        alert = AlertContent(
            intent.getStringExtra(EXTRA_TITLE) ?: "Alerte ShiftLimit",
            intent.getStringExtra(EXTRA_BODY) ?: "",
            intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1)
        )
    }

    private data class AlertContent(val title: String, val body: String, val notificationId: Int)

    companion object {
        const val EXTRA_TITLE = "alert_title"
        const val EXTRA_BODY = "alert_body"
        const val EXTRA_NOTIFICATION_ID = "alert_notification_id"
    }
}
