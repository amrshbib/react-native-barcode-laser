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
    }

    override fun onHostResume() {
        if (registered && receiver == null) registerReceiver()
    }

    override fun onHostPause() {}

    override fun onHostDestroy() {
        unregisterReceiver()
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
            promise.resolve(true)
        } catch (e: Throwable) {
            promise.reject("ERR_CONFIGURE", e.message, e)
        }
    }

    @ReactMethod
    fun start(promise: Promise) {
        try {
            registerReceiver()
            registered = true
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
            promise.resolve(true)
        } catch (e: Throwable) {
            promise.reject("ERR_STOP", e.message, e)
        }
    }

    @ReactMethod
    fun trigger(promise: Promise) {
        try {
            val intent = Intent("com.sunmi.scanner.ACTION_SCAN")
            reactContext.sendBroadcast(intent)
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
