package com.amrshbib.barcodelaser

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import android.view.KeyEvent
import android.view.Window
import android.content.ServiceConnection
import android.content.ComponentName
import android.os.IBinder
import com.sunmi.scanner.IScanInterface
import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.LifecycleEventListener
import com.facebook.react.bridge.Promise
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.bridge.ReactContextBaseJavaModule
import com.facebook.react.bridge.ReactMethod
import com.facebook.react.bridge.ReadableArray
import com.facebook.react.bridge.ReadableMap
import com.facebook.react.bridge.WritableMap
import com.facebook.react.modules.core.DeviceEventManagerModule

class BarcodeLaserModule(private val reactContext: ReactApplicationContext) :
    ReactContextBaseJavaModule(reactContext), LifecycleEventListener {

    companion object {
        const val NAME = "BarcodeLaser"
        private const val TAG = "BarcodeLaser"
        private const val EVENT_SCAN = "BarcodeLaserScan"
        private const val EVENT_ERROR = "BarcodeLaserError"

        private val DEFAULT_ACTIONS = listOf(
            "com.sunmi.scanner.ACTION_DATA_CODE_RECEIVED",
            "com.sunmi.scanner.Broadcast",
            "android.intent.ACTION_DECODE_DATA",
            "nlscan.action.SCANNER_RESULT",
            "scan.rcv.message",
            "com.honeywell.decode.intent.action.SCANNER_RESULT",
            "com.symbol.datawedge.api.RESULT_ACTION"
        )

        private val DEFAULT_EXTRAS = listOf(
            "data",
            "code",
            "barcode_string",
            "barcode",
            "SCAN_BARCODE1",
            "EXTRA_BARCODE_DECODING_DATA",
            "scannerdata",
            "com.symbol.datawedge.data_string"
        )

        private val DEFAULT_TYPE_EXTRAS = listOf(
            "source_byte",
            "SCAN_BARCODE_TYPE",
            "barcodeType",
            "EXTRA_BARCODE_DECODING_SYMBOLE",
            "com.symbol.datawedge.label_type"
        )
    }

    override fun getName() = NAME

    private var receiver: BroadcastReceiver? = null
    private var registered = false
    private var listenerCount = 0

    private var originalCallback: Window.Callback? = null
    private var isIntercepting = false

    private var scanInterface: IScanInterface? = null
    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            scanInterface = IScanInterface.Stub.asInterface(service)
            Log.d(TAG, "Sunmi Scanner Service Connected")
        }
        override fun onServiceDisconnected(name: ComponentName?) {
            scanInterface = null
            Log.d(TAG, "Sunmi Scanner Service Disconnected")
        }
    }

    private var mode: String = "broadcast"
    private var actions: List<String> = DEFAULT_ACTIONS
    private var extras: List<String> = DEFAULT_EXTRAS
    private var beepOnSuccess: Boolean = true
    private var vibrateOnSuccess: Boolean = false
    private var vibrateDurationMs: Long = 60
    private var stripWhitespace: Boolean = true
    private var minLength: Int = 1
    private var maxLength: Int = 0
    private var debounceMs: Long = 50

    private var lastEmittedCode: String? = null
    private var lastEmittedAt: Long = 0

    init {
        reactContext.addLifecycleEventListener(this)
        bindSunmiService()
    }

    private fun bindSunmiService() {
        try {
            val intent = Intent()
            intent.setPackage("com.sunmi.scanner")
            intent.action = "com.sunmi.scanner.IScanInterface"
            val bound = reactContext.bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE)
            Log.d(TAG, "bindService returned: $bound")
            if (!bound) {
                Log.w(TAG, "bindService failed - Sunmi scanner service not found on this device")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to bind Sunmi Scanner Service: ${e.message}")
        }
    }

    override fun onHostResume() {
        if (registered && receiver == null) registerReceiver()
    }

    override fun onHostPause() {}

    override fun onHostDestroy() {
        unregisterReceiver()
        try {
            reactContext.unbindService(serviceConnection)
        } catch (e: Exception) {
            // Ignore
        }
    }

    @ReactMethod
    fun addListener(eventName: String) {
        listenerCount += 1
    }

    @ReactMethod
    fun removeListeners(count: Int) {
        listenerCount = maxOf(0, listenerCount - count)
    }

    @ReactMethod
    fun isAvailable(promise: Promise) {
        promise.resolve(true)
    }

    @ReactMethod
    fun getDeviceInfo(promise: Promise) {
        val info = Arguments.createMap()
        val manufacturer = Build.MANUFACTURER ?: ""
        val model = Build.MODEL ?: ""
        val brand = Build.BRAND ?: ""
        info.putString("manufacturer", manufacturer)
        info.putString("model", model)
        info.putString("brand", brand)
        info.putInt("sdkInt", Build.VERSION.SDK_INT)
        val lower = (manufacturer + " " + brand + " " + model).lowercase()
        info.putBoolean("isSunmi", lower.contains("sunmi"))
        info.putBoolean("isZebra", lower.contains("zebra") || lower.contains("symbol"))
        info.putBoolean("isHoneywell", lower.contains("honeywell"))
        info.putBoolean("isChainway", lower.contains("chainway"))
        info.putBoolean("isUrovo", lower.contains("urovo"))
        promise.resolve(info)
    }

    @ReactMethod
    fun configure(options: ReadableMap, promise: Promise) {
        try {
            mode = if (options.hasKey("mode")) options.getString("mode") ?: "broadcast" else "broadcast"
            actions = readArrayOrDefault(options, "actions", DEFAULT_ACTIONS)
            extras = readArrayOrDefault(options, "extras", DEFAULT_EXTRAS)
            beepOnSuccess = if (options.hasKey("beepOnSuccess")) options.getBoolean("beepOnSuccess") else true
            vibrateOnSuccess = if (options.hasKey("vibrateOnSuccess")) options.getBoolean("vibrateOnSuccess") else false
            vibrateDurationMs = if (options.hasKey("vibrateDurationMs")) options.getInt("vibrateDurationMs").toLong() else 60L
            stripWhitespace = if (options.hasKey("stripWhitespace")) options.getBoolean("stripWhitespace") else true
            minLength = if (options.hasKey("minLength")) options.getInt("minLength") else 1
            maxLength = if (options.hasKey("maxLength")) options.getInt("maxLength") else 0
            debounceMs = if (options.hasKey("debounceMs")) options.getInt("debounceMs").toLong() else 50L

            if (registered) {
                unregisterReceiver()
                registerReceiver()
            }

            if (mode == "broadcast") {
                configureHardware()
            }

            promise.resolve(true)
        } catch (e: Throwable) {
            promise.reject("ERR_CONFIGURE", e.message, e)
        }
    }

    private fun configureHardware() {
        val manufacturer = Build.MANUFACTURER.lowercase()
        val brand = Build.BRAND.lowercase()
        val model = Build.MODEL.lowercase()
        val deviceDesc = "$manufacturer $brand $model"

        if (deviceDesc.contains("sunmi")) {
            try {
                // Sunmi: Method 1 - ACTION_SET_CONFIG
                // out_mode: 0: Keyboard, 1: Broadcast, 2: Keyboard + Broadcast
                listOf("out_mode" to 1, "advanced_config_enter" to 0, "advanced_config_enter_state" to 0, "advanced_config_tab" to 0, "advanced_config_space" to 0).forEach { (key, value) ->
                    val intent = Intent("com.sunmi.scanner.ACTION_SET_CONFIG")
                    intent.putExtra("key", key)
                    intent.putExtra("value", value)
                    reactContext.sendBroadcast(intent)
                }

                // Sunmi: Method 2 - ACTION_BAR_DEVICES_SETTING
                // type 2: Broadcast mode
                val intent2 = Intent("com.sunmi.scanner.ACTION_BAR_DEVICES_SETTING")
                intent2.putExtra("type", 2)
                reactContext.sendBroadcast(intent2)

                // Sunmi: Method 3 - Disable keyboard output specifically
                val intent3 = Intent("com.sunmi.scanner.ACTION_SCAN_MODE")
                intent3.putExtra("mode", 1) // 1 is usually broadcast/developer mode
                reactContext.sendBroadcast(intent3)
            } catch (e: Exception) {
                Log.w(TAG, "Failed to configure Sunmi scanner hardware: ${e.message}")
            }
        }

        if (deviceDesc.contains("zebra") || deviceDesc.contains("symbol") || deviceDesc.contains("motorola")) {
            try {
                // Zebra: Disable Keystroke Output
                val bundle = Bundle().apply {
                    putString("com.symbol.datawedge.api.SET_CONFIG", "{\"PLUGIN_CONFIG\":{\"PLUGIN_NAME\":\"KEYSTROKE\",\"PARAM_LIST\":{\"keystroke_output_enabled\":\"false\"}}}")
                }
                val intent = Intent("com.symbol.datawedge.api.ACTION")
                intent.putExtra("com.symbol.datawedge.api.SET_CONFIG", bundle)
                reactContext.sendBroadcast(intent)

                // Zebra: Force Intent Output
                val bundle2 = Bundle().apply {
                    putString("com.symbol.datawedge.api.SET_CONFIG", "{\"PLUGIN_CONFIG\":{\"PLUGIN_NAME\":\"INTENT\",\"PARAM_LIST\":{\"intent_output_enabled\":\"true\",\"intent_delivery\":\"2\"}}}")
                }
                val intent2 = Intent("com.symbol.datawedge.api.ACTION")
                intent2.putExtra("com.symbol.datawedge.api.SET_CONFIG", bundle2)
                reactContext.sendBroadcast(intent2)
            } catch (e: Exception) {
                Log.w(TAG, "Failed to configure Zebra scanner hardware: ${e.message}")
            }
        }
    }

    @ReactMethod
    fun start(promise: Promise) {
        try {
            if (mode == "broadcast") {
                configureHardware()
            }
            registerReceiver()
            registered = true
            
            reactContext.runOnUiQueueThread {
                applyKeyInterception()
            }
            
            promise.resolve(true)
        } catch (e: Throwable) {
            emitError("ERR_START", e.message ?: "Failed to start scanner")
            promise.reject("ERR_START", e.message, e)
        }
    }

    @ReactMethod
    fun stop(promise: Promise) {
        try {
            unregisterReceiver()
            registered = false
            
            reactContext.runOnUiQueueThread {
                removeKeyInterception()
            }
            
            promise.resolve(true)
        } catch (e: Throwable) {
            promise.reject("ERR_STOP", e.message, e)
        }
    }

    private fun applyKeyInterception() {
        if (isIntercepting) return
        val activity = reactContext.currentActivity ?: return
        val window = activity.window
        val currentCallback = window.callback
        
        // Don't wrap if we already did
        if (currentCallback is KeyInterceptorCallback) return
        
        originalCallback = currentCallback
        window.callback = KeyInterceptorCallback(currentCallback)
        isIntercepting = true
    }

    private fun removeKeyInterception() {
        if (!isIntercepting) return
        val activity = reactContext.currentActivity ?: return
        val window = activity.window
        val currentCallback = window.callback
        
        if (currentCallback is KeyInterceptorCallback) {
            window.callback = currentCallback.original
        } else if (originalCallback != null) {
            window.callback = originalCallback
        }
        
        isIntercepting = false
    }

    private class KeyInterceptorCallback(val original: Window.Callback) : Window.Callback {
        override fun dispatchKeyEvent(event: KeyEvent?): Boolean {
            if (event != null && (event.keyCode == KeyEvent.KEYCODE_ENTER || 
                                  event.keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER ||
                                  event.keyCode == KeyEvent.KEYCODE_DPAD_CENTER)) {
                // Consume the event to prevent accidental clicks
                return true
            }
            return original.dispatchKeyEvent(event)
        }

        override fun dispatchKeyShortcutEvent(event: KeyEvent?) = original.dispatchKeyShortcutEvent(event)
        override fun dispatchTouchEvent(event: android.view.MotionEvent?) = original.dispatchTouchEvent(event)
        override fun dispatchTrackballEvent(event: android.view.MotionEvent?) = original.dispatchTrackballEvent(event)
        override fun dispatchGenericMotionEvent(event: android.view.MotionEvent?) = original.dispatchGenericMotionEvent(event)
        override fun dispatchPopulateAccessibilityEvent(event: android.view.accessibility.AccessibilityEvent?) = original.dispatchPopulateAccessibilityEvent(event)
        override fun onCreatePanelView(featureId: Int) = original.onCreatePanelView(featureId)
        override fun onCreatePanelMenu(featureId: Int, menu: android.view.Menu) = original.onCreatePanelMenu(featureId, menu)
        override fun onPreparePanel(featureId: Int, view: android.view.View?, menu: android.view.Menu) = original.onPreparePanel(featureId, view, menu)
        override fun onMenuOpened(featureId: Int, menu: android.view.Menu) = original.onMenuOpened(featureId, menu)
        override fun onMenuItemSelected(featureId: Int, item: android.view.MenuItem) = original.onMenuItemSelected(featureId, item)
        override fun onWindowAttributesChanged(attrs: android.view.WindowManager.LayoutParams?) = original.onWindowAttributesChanged(attrs)
        override fun onContentChanged() = original.onContentChanged()
        override fun onWindowFocusChanged(hasFocus: Boolean) = original.onWindowFocusChanged(hasFocus)
        override fun onAttachedToWindow() = original.onAttachedToWindow()
        override fun onDetachedFromWindow() = original.onDetachedFromWindow()
        override fun onPanelClosed(featureId: Int, menu: android.view.Menu) = original.onPanelClosed(featureId, menu)
        override fun onSearchRequested() = original.onSearchRequested()
        override fun onSearchRequested(searchEvent: android.view.SearchEvent?) = original.onSearchRequested(searchEvent)
        override fun onWindowStartingActionMode(callback: android.view.ActionMode.Callback?) = original.onWindowStartingActionMode(callback)
        override fun onWindowStartingActionMode(callback: android.view.ActionMode.Callback?, type: Int) = original.onWindowStartingActionMode(callback, type)
        override fun onActionModeStarted(mode: android.view.ActionMode?) = original.onActionModeStarted(mode)
        override fun onActionModeFinished(mode: android.view.ActionMode?) = original.onActionModeFinished(mode)
    }

    @ReactMethod
    fun trigger(promise: Promise) {
        Log.d(TAG, "trigger() called. AIDL bound: ${scanInterface != null}")
        try {
            if (scanInterface != null) {
                // Strategy 1: Direct AIDL scan() call
                try {
                    scanInterface?.scan()
                    Log.d(TAG, "AIDL scan() called successfully")
                    promise.resolve(true)
                    return
                } catch (e: Exception) {
                    Log.w(TAG, "AIDL scan() failed: ${e.message}")
                }

                // Strategy 2: sendKeyEvent with Sunmi scan key codes
                val scanKeyCodes = intArrayOf(520, 521, KeyEvent.KEYCODE_F9, KeyEvent.KEYCODE_F10)
                for (keyCode in scanKeyCodes) {
                    try {
                        scanInterface?.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
                        Thread.sleep(50)
                        scanInterface?.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
                        Log.d(TAG, "sendKeyEvent keyCode=$keyCode sent")
                        promise.resolve(true)
                        return
                    } catch (e: Exception) {
                        Log.w(TAG, "sendKeyEvent keyCode=$keyCode failed: ${e.message}")
                    }
                }
            }

            // Strategy 3: Broadcast intents (Fallback)
            Log.d(TAG, "Falling back to broadcasts")
            reactContext.sendBroadcast(Intent("com.sunmi.scanner.ACTION_SCAN").setPackage("com.sunmi.scanner"))
            reactContext.sendBroadcast(Intent("com.sunmi.scanner.ACTION_START_SCAN").setPackage("com.sunmi.scanner"))
            reactContext.sendBroadcast(Intent("com.sunmi.scanner.ACTION_SCAN"))
            
            // Zebra
            val zebraIntent = Intent("com.symbol.datawedge.api.ACTION")
            zebraIntent.putExtra("com.symbol.datawedge.api.SOFT_SCAN_TRIGGER", "START_SCANNING")
            reactContext.sendBroadcast(zebraIntent)
            
            promise.resolve(true)
        } catch (e: Throwable) {
            Log.e(TAG, "trigger() crashed: ${e.message}")
            promise.resolve(false)
        }
    }

    @ReactMethod
    fun stopTrigger(promise: Promise) {
        try {
            // Strategy 1: AIDL sendKeyEvent (ACTION_DOWN stops scanning)
            if (scanInterface != null) {
                try {
                    val keyEvent = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BUTTON_1)
                    scanInterface?.sendKeyEvent(keyEvent)
                } catch (e: Exception) {
                    Log.w(TAG, "sendKeyEvent(STOP) failed: ${e.message}")
                }
                try {
                    scanInterface?.stop()
                } catch (e: Exception) {
                    Log.w(TAG, "AIDL stop() failed: ${e.message}")
                }
            }

            // Strategy 2: Broadcast
            reactContext.sendBroadcast(Intent("com.sunmi.scanner.ACTION_STOP").setPackage("com.sunmi.scanner"))
            reactContext.sendBroadcast(Intent("com.sunmi.scanner.ACTION_STOP_SCAN").setPackage("com.sunmi.scanner"))
            reactContext.sendBroadcast(Intent("com.sunmi.scanner.ACTION_STOP"))
            
            // Zebra: SOFT_SCAN_TRIGGER
            val zebraIntent = Intent("com.symbol.datawedge.api.ACTION")
            zebraIntent.putExtra("com.symbol.datawedge.api.SOFT_SCAN_TRIGGER", "STOP_SCANNING")
            reactContext.sendBroadcast(zebraIntent)
            
            promise.resolve(true)
        } catch (e: Throwable) {
            promise.resolve(false)
        }
    }

    @ReactMethod
    fun beep(promise: Promise) {
        try {
            playBeep()
            promise.resolve(true)
        } catch (e: Throwable) {
            promise.resolve(false)
        }
    }

    @ReactMethod
    fun vibrate(durationMs: Int, promise: Promise) {
        try {
            performVibrate(durationMs.toLong())
            promise.resolve(true)
        } catch (e: Throwable) {
            promise.resolve(false)
        }
    }

    @ReactMethod
    fun injectScan(data: String, type: String?, promise: Promise) {
        try {
            emitScan(data, type, source = "manual", action = null, extra = null)
            promise.resolve(true)
        } catch (e: Throwable) {
            promise.reject("ERR_INJECT", e.message, e)
        }
    }

    private fun readArrayOrDefault(options: ReadableMap, key: String, default: List<String>): List<String> {
        if (!options.hasKey(key) || options.isNull(key)) return default
        val arr: ReadableArray = options.getArray(key) ?: return default
        if (arr.size() == 0) return default
        val out = ArrayList<String>(arr.size())
        for (i in 0 until arr.size()) {
            val v = arr.getString(i)
            if (!v.isNullOrEmpty()) out.add(v)
        }
        return if (out.isEmpty()) default else out
    }

    @Synchronized
    private fun registerReceiver() {
        if (receiver != null) return
        if (mode == "wedge") return

        val filter = IntentFilter().apply {
            actions.forEach { addAction(it) }
            priority = 999
        }

        receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                handleScanIntent(intent)
            }
        }

        try {
            if (Build.VERSION.SDK_INT >= 33) {
                reactContext.registerReceiver(
                    receiver,
                    filter,
                    Context.RECEIVER_EXPORTED
                )
            } else {
                reactContext.registerReceiver(receiver, filter)
            }
        } catch (e: Throwable) {
            Log.w(TAG, "Failed to register receiver: ${e.message}")
            receiver = null
            throw e
        }
    }

    @Synchronized
    private fun unregisterReceiver() {
        val r = receiver ?: return
        try {
            reactContext.unregisterReceiver(r)
        } catch (e: Throwable) {
            Log.w(TAG, "Failed to unregister receiver: ${e.message}")
        }
        receiver = null
    }

    private fun handleScanIntent(intent: Intent?) {
        if (intent == null) return
        val action = intent.action ?: return
        val extrasBundle: Bundle = intent.extras ?: Bundle.EMPTY

        var matchedKey: String? = null
        var data: String? = null

        for (key in extras) {
            if (extrasBundle.containsKey(key)) {
                val raw = extrasBundle.get(key)
                val str = when (raw) {
                    is String -> raw
                    is ByteArray -> String(raw, Charsets.UTF_8)
                    null -> null
                    else -> raw.toString()
                }
                if (!str.isNullOrEmpty()) {
                    data = str
                    matchedKey = key
                    break
                }
            }
        }

        if (data.isNullOrEmpty()) {
            for (key in extrasBundle.keySet()) {
                val raw = extrasBundle.get(key)
                val candidate = when (raw) {
                    is String -> raw
                    is ByteArray -> String(raw, Charsets.UTF_8)
                    else -> null
                }
                if (!candidate.isNullOrEmpty() && candidate.length >= minLength) {
                    data = candidate
                    matchedKey = key
                    break
                }
            }
        }

        if (data.isNullOrEmpty()) return

        var typeStr: String? = null
        for (typeKey in DEFAULT_TYPE_EXTRAS) {
            if (extrasBundle.containsKey(typeKey)) {
                val raw = extrasBundle.get(typeKey)
                if (raw != null) {
                    typeStr = raw.toString()
                    break
                }
            }
        }

        emitScan(data, typeStr, source = "broadcast", action = action, extra = matchedKey)
    }

    private fun emitScan(rawData: String, type: String?, source: String, action: String?, extra: String?) {
        var data = rawData
        if (stripWhitespace) data = data.trim()
        if (data.isEmpty()) return
        if (data.length < minLength) return
        if (maxLength in 1 until data.length) return

        val now = System.currentTimeMillis()
        if (lastEmittedCode == data && (now - lastEmittedAt) < debounceMs) {
            return
        }
        lastEmittedCode = data
        lastEmittedAt = now

        if (beepOnSuccess) playBeep()
        if (vibrateOnSuccess) performVibrate(vibrateDurationMs)

        val payload: WritableMap = Arguments.createMap().apply {
            putString("data", data)
            if (type != null) putString("type", type)
            putString("source", source)
            if (action != null) putString("action", action)
            if (extra != null) putString("extra", extra)
            putDouble("timestamp", now.toDouble())
        }
        sendEvent(EVENT_SCAN, payload)
    }

    private fun emitError(code: String, message: String) {
        val payload: WritableMap = Arguments.createMap().apply {
            putString("code", code)
            putString("message", message)
        }
        sendEvent(EVENT_ERROR, payload)
    }

    private fun sendEvent(name: String, params: WritableMap) {
        try {
            if (!reactContext.hasActiveReactInstance()) return
            reactContext
                .getJSModule(DeviceEventManagerModule.RCTDeviceEventEmitter::class.java)
                .emit(name, params)
        } catch (e: Throwable) {
            Log.w(TAG, "sendEvent failed: ${e.message}")
        }
    }

    private fun playBeep() {
        try {
            val tg = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 100)
            tg.startTone(ToneGenerator.TONE_PROP_BEEP, 120)
            Thread {
                try { Thread.sleep(160) } catch (_: InterruptedException) {}
                try { tg.release() } catch (_: Throwable) {}
            }.start()
        } catch (e: Throwable) {
            Log.w(TAG, "playBeep failed: ${e.message}")
        }
    }

    @Suppress("DEPRECATION")
    private fun performVibrate(durationMs: Long) {
        val v = reactContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
        if (!v.hasVibrator()) return
        if (Build.VERSION.SDK_INT >= 26) {
            v.vibrate(VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            v.vibrate(durationMs)
        }
    }
}
