package com.myshop.emilocker

import android.app.admin.DevicePolicyManager
import android.content.*
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.work.*
import java.util.concurrent.TimeUnit

class MainActivity : AppCompatActivity() {

    private lateinit var dpm: DevicePolicyManager
    private lateinit var adminComponent: ComponentName
    private lateinit var statusText: TextView
    private lateinit var btnAdmin: Button
    private lateinit var btnOverlay: Button
    private lateinit var btnAccess: Button
    private lateinit var btnBattery: Button
    private lateinit var mobileInput: EditText
    private lateinit var btnSave: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        adminComponent = ComponentName(this, MyDeviceAdminReceiver::class.java)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#0F172A"))
            setPadding(56, 56, 56, 56)
        }

        val title = TextView(this).apply {
            text = "🛡️ EMI Security Setup"
            textSize = 24f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        statusText = TextView(this).apply {
            textSize = 14f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, 20, 0, 32)
            gravity = Gravity.CENTER
        }

        btnAdmin = Button(this).apply {
            text = "1. Enable Device Admin"
            setOnClickListener {
                val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                    putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent)
                    putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Required for EMI device protection")
                }
                startActivity(intent)
            }
        }

        btnOverlay = Button(this).apply {
            text = "2. Allow Display Over Other Apps (Required)"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            }
        }

        btnAccess = Button(this).apply {
            text = "3. Enable Accessibility Service"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }

        btnBattery = Button(this).apply {
            text = "4. Disable Battery Optimization"
            setOnClickListener {
                try {
                    val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))
                    startActivity(intent)
                } catch (_: Exception) {}
            }
        }

        mobileInput = EditText(this).apply {
            hint = "Enter Customer Mobile Number"
            setHintTextColor(Color.GRAY)
            setTextColor(Color.WHITE)
            setPadding(30, 30, 30, 30)
        }

        btnSave = Button(this).apply {
            text = "✅ ACTIVATE EMI LOCK PROTECTION"
            setBackgroundColor(Color.parseColor("#4F46E5"))
            setTextColor(Color.WHITE)
            setOnClickListener {
                val mobile = mobileInput.text.toString().trim()
                if (mobile.isEmpty()) {
                    Toast.makeText(this@MainActivity, "Please enter Customer Mobile Number", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val prefs = getSharedPreferences("EMI_PREFS", Context.MODE_PRIVATE)
                prefs.edit().putString("customerId", mobile).apply()

                startForegroundService(Intent(this@MainActivity, LockService::class.java))
                val work = PeriodicWorkRequestBuilder<OfflineCheckWorker>(1, TimeUnit.HOURS).build()
                WorkManager.getInstance(this@MainActivity).enqueueUniquePeriodicWork("OfflineEMI", ExistingPeriodicWorkPolicy.KEEP, work)

                Toast.makeText(this@MainActivity, "Protection Activated Successfully!", Toast.LENGTH_LONG).show()
                finish()
            }
        }

        layout.addView(title)
        layout.addView(statusText)
        layout.addView(btnAdmin)
        layout.addView(btnOverlay)
        layout.addView(btnAccess)
        layout.addView(btnBattery)
        layout.addView(mobileInput)
        layout.addView(btnSave)
        setContentView(layout)
    }

    override fun onResume() {
        super.onResume()
        val isOwner = dpm.isDeviceOwnerApp(packageName)
        val overlayOk = Settings.canDrawOverlays(this)
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        val batteryOk = pm.isIgnoringBatteryOptimizations(packageName)

        if (isOwner) {
            statusText.text = "Mode: FULL DEVICE OWNER (100% Kiosk Lock)"
            btnAdmin.visibility = View.GONE
            btnAccess.visibility = View.GONE
            btnOverlay.visibility = if (overlayOk) View.GONE else View.VISIBLE
            btnBattery.visibility = if (batteryOk) View.GONE else View.VISIBLE
            btnSave.isEnabled = overlayOk
        } else {
            statusText.text = "Mode: HYBRID DATA-SAFE LOCK\nComplete all required permissions below:"
            val adminOk = dpm.isAdminActive(adminComponent)
            val accessOk = isAccessibilityEnabled()

            btnAdmin.visibility = if (adminOk) View.GONE else View.VISIBLE
            btnOverlay.visibility = if (overlayOk) View.GONE else View.VISIBLE
            btnAccess.visibility = if (accessOk) View.GONE else View.VISIBLE
            btnBattery.visibility = if (batteryOk) View.GONE else View.VISIBLE
            btnSave.isEnabled = adminOk && overlayOk && accessOk
        }
    }

    private fun isAccessibilityEnabled(): Boolean {
        val expected = "$packageName/${LockAccessibilityService::class.java.canonicalName}"
        val enabledServices = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabledServices)
        while (splitter.hasNext()) {
            if (splitter.next().equals(expected, ignoreCase = true)) return true
        }
        return false
    }
}
