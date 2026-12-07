package com.myshop.emilocker

import android.accessibilityservice.AccessibilityService
import android.app.*
import android.app.admin.DevicePolicyManager
import android.content.*
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.view.*
import android.view.accessibility.AccessibilityEvent
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationCompat
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.google.firebase.firestore.FirebaseFirestore
import java.time.LocalDate

class LockService : Service() {

    companion object {
        private var overlayView: View? = null

        fun showSystemOverlay(context: Context) {
            if (!Settings.canDrawOverlays(context)) return
            if (overlayView != null) return

            Handler(Looper.getMainLooper()).post {
                try {
                    val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
                    val prefs = context.getSharedPreferences("EMI_PREFS", Context.MODE_PRIVATE)
                    val due = prefs.getString("dueAmount", "0") ?: "0"
                    val customMsg = prefs.getString("customMessage", "Please pay your pending EMI to unlock this device immediately.") ?: ""

                    val container = LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.CENTER
                        setBackgroundColor(Color.parseColor("#991B1B"))
                        setPadding(60, 60, 60, 60)
                    }

                    val title = TextView(context).apply {
                        text = "🔒 DEVICE LOCKED
EMI PAYMENT OVERDUE"
                        textSize = 24f
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(Color.WHITE)
                        gravity = Gravity.CENTER
                    }

                    val amountBox = TextView(context).apply {
                        text = "
Pending Due: ₹$due
"
                        textSize = 22f
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(Color.parseColor("#FDE047"))
                        gravity = Gravity.CENTER
                    }

                    val msgView = TextView(context).apply {
                        text = "$customMsg

"
                        textSize = 16f
                        setTextColor(Color.WHITE)
                        gravity = Gravity.CENTER
                    }

                    val openFullBtn = Button(context).apply {
                        text = "📞 Call Shop / Emergency Options"
                        setBackgroundColor(Color.WHITE)
                        setTextColor(Color.BLACK)
                        setOnClickListener {
                            removeSystemOverlay(context)
                            val intent = Intent(context, LockActivity::class.java).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                            }
                            context.startActivity(intent)
                        }
                    }

                    container.addView(title)
                    container.addView(amountBox)
                    container.addView(msgView)
                    container.addView(openFullBtn)

                    val params = WindowManager.LayoutParams(
                        WindowManager.LayoutParams.MATCH_PARENT,
                        WindowManager.LayoutParams.MATCH_PARENT,
                        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                                WindowManager.LayoutParams.FLAG_FULLSCREEN or
                                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
                        PixelFormat.TRANSLUCENT
                    )
                    params.gravity = Gravity.CENTER

                    wm.addView(container, params)
                    overlayView = container
                } catch (_: Exception) {}
            }
        }

        fun removeSystemOverlay(context: Context) {
            Handler(Looper.getMainLooper()).post {
                try {
                    val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
                    overlayView?.let {
                        wm.removeView(it)
                        overlayView = null
                    }
                } catch (_: Exception) {
                    overlayView = null
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val channelId = "emi_lock_channel"
        val channel = NotificationChannel(channelId, "EMI Security Service", NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        val notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("EMI Device Protection Active")
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .build()
        startForeground(1, notification)

        val prefs = getSharedPreferences("EMI_PREFS", Context.MODE_PRIVATE)
        val customerId = prefs.getString("customerId", null) ?: return START_STICKY

        FirebaseFirestore.getInstance().collection("customers").document(customerId)
            .addSnapshotListener { snap, _ ->
                if (snap != null && snap.exists()) {
                    val locked = snap.getBoolean("isLocked") ?: false
                    val due = snap.getString("dueAmount") ?: "0"
                    val nextDate = snap.getString("nextDueDate") ?: ""
                    val customMsg = snap.getString("customMessage") ?: "Please pay your pending EMI to unlock this device immediately."

                    prefs.edit()
                        .putBoolean("isLocked", locked)
                        .putString("dueAmount", due)
                        .putString("nextDueDate", nextDate)
                        .putString("customMessage", customMsg)
                        .apply()

                    if (locked) {
                        showSystemOverlay(this)
                        val lockIntent = Intent(this, LockActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                        }
                        startActivity(lockIntent)
                    } else {
                        removeSystemOverlay(this)
                        sendBroadcast(Intent("UNLOCK_DEVICE_ACTION"))
                    }
                }
            }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

class LockActivity : AppCompatActivity() {
    private var tapCount = 0
    private val unlockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            LockService.removeSystemOverlay(this@LockActivity)
            try { stopLockTask() } catch (_: Exception) {}
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LockService.removeSystemOverlay(this)
        registerReceiver(unlockReceiver, IntentFilter("UNLOCK_DEVICE_ACTION"), RECEIVER_EXPORTED)

        window.addFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
            WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
        )

        val prefs = getSharedPreferences("EMI_PREFS", Context.MODE_PRIVATE)
        val due = prefs.getString("dueAmount", "0")
        val customMsg = prefs.getString("customMessage", "Please pay your pending EMI to unlock this device immediately.")

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#991B1B"))
            setPadding(56, 56, 56, 56)
        }

        val header = TextView(this).apply {
            text = "⚠️ EMI OVERDUE
PHONE LOCKED"
            textSize = 26f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setOnClickListener {
                tapCount++
                if (tapCount >= 10) {
                    tapCount = 0
                    showAdminEscape()
                }
            }
        }

        val amountText = TextView(this).apply {
            text = "
Pending Amount: ₹$due
"
            textSize = 22f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#FDE047"))
            gravity = Gravity.CENTER
        }

        val info = TextView(this).apply {
            text = "$customMsg

"
            textSize = 16f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }

        val callShop = Button(this).apply {
            text = "📞 Call Shop Owner"
            setBackgroundColor(Color.WHITE)
            setTextColor(Color.BLACK)
            setOnClickListener {
                // APNA DUKAAN KA NUMBER YAHAN DALEIN
                startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:9064335701")))
            }
        }

        val spacer = Space(this).apply { minimumHeight = 24 }

        val emergency = Button(this).apply {
            text = "🚨 Emergency Call (112)"
            setBackgroundColor(Color.parseColor("#1E293B"))
            setTextColor(Color.WHITE)
            setOnClickListener {
                startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:112")))
            }
        }

        layout.addView(header)
        layout.addView(amountText)
        layout.addView(info)
        layout.addView(callShop)
        layout.addView(spacer)
        layout.addView(emergency)
        setContentView(layout)

        val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        if (dpm.isDeviceOwnerApp(packageName)) {
            startLockTask()
        }
    }

    override fun onPause() {
        super.onPause()
        val prefs = getSharedPreferences("EMI_PREFS", Context.MODE_PRIVATE)
        if (prefs.getBoolean("isLocked", false)) {
            LockService.showSystemOverlay(this)
        }
    }

    private fun showAdminEscape() {
        val input = EditText(this).apply { hint = "Enter Admin PIN" }
        AlertDialog.Builder(this)
            .setTitle("Shop Admin Escape")
            .setView(input)
            .setPositiveButton("Unlock & Remove") { _, _ ->
                if (input.text.toString() == "1234") {
                    val prefs = getSharedPreferences("EMI_PREFS", Context.MODE_PRIVATE)
                    prefs.edit().putBoolean("isLocked", false).apply()
                    LockService.removeSystemOverlay(this)
                    val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
                    if (dpm.isDeviceOwnerApp(packageName)) {
                        try { stopLockTask() } catch (_: Exception) {}
                        dpm.clearDeviceOwnerApp(packageName)
                    }
                    finish()
                }
            }
            .show()
    }

    override fun onBackPressed() {}

    override fun onDestroy() {
        super.onDestroy()
        try { unregisterReceiver(unlockReceiver) } catch (_: Exception) {}
    }
}

class LockAccessibilityService : AccessibilityService() {
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val prefs = getSharedPreferences("EMI_PREFS", Context.MODE_PRIVATE)
        val isLocked = prefs.getBoolean("isLocked", false)
        val pkg = event?.packageName?.toString() ?: return

        if (isLocked && pkg != packageName && !pkg.contains("dialer") && !pkg.contains("telecom")) {
            LockService.showSystemOverlay(this)
            val intent = Intent(this, LockActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            }
            startActivity(intent)
        }
    }
    override fun onInterrupt() {}
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            context.startForegroundService(Intent(context, LockService::class.java))
            val prefs = context.getSharedPreferences("EMI_PREFS", Context.MODE_PRIVATE)
            if (prefs.getBoolean("isLocked", false)) {
                LockService.showSystemOverlay(context)
                val lockIntent = Intent(context, LockActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                }
                context.startActivity(lockIntent)
            }
        }
    }
}

class OfflineCheckWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {
    override fun doWork(): Result {
        val prefs = applicationContext.getSharedPreferences("EMI_PREFS", Context.MODE_PRIVATE)
        val dueDateStr = prefs.getString("nextDueDate", null) ?: return Result.success()
        try {
            val dueDate = LocalDate.parse(dueDateStr)
            if (LocalDate.now().isAfter(dueDate)) {
                prefs.edit().putBoolean("isLocked", true).apply()
                LockService.showSystemOverlay(applicationContext)
                val intent = Intent(applicationContext, LockActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                }
                applicationContext.startActivity(intent)
            }
        } catch (_: Exception) {}
        return Result.success()
    }
}
