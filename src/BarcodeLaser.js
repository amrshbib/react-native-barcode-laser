"use strict";

import { NativeEventEmitter, NativeModules, Platform } from "react-native";

const LINKING_ERROR =
  "@amrshbib/react-native-barcode-laser is not linked.\n" +
  "- Make sure the package is installed and Android autolinking ran (cd android && ./gradlew clean).\n" +
  "- Rebuild the app after installation (npx react-native run-android).\n" +
  "- iOS is not supported by this package.";

const NativeBarcodeLaser = NativeModules.BarcodeLaser
  ? NativeModules.BarcodeLaser
  : new Proxy(
      {},
      {
        get() {
          throw new Error(LINKING_ERROR);
        },
      }
    );

const NATIVE_EVENT = "BarcodeLaserScan";
const ERROR_EVENT = "BarcodeLaserError";

const DEFAULT_INTENT_ACTIONS = [
  "com.sunmi.scanner.ACTION_DATA_CODE_RECEIVED",
  "com.sunmi.scanner.Broadcast",
  "android.intent.ACTION_DECODE_DATA",
  "nlscan.action.SCANNER_RESULT",
  "scan.rcv.message",
  "com.honeywell.decode.intent.action.SCANNER_RESULT",
  "com.symbol.datawedge.api.RESULT_ACTION",
];

const DEFAULT_INTENT_EXTRAS = [
  "data",
  "code",
  "barcode_string",
  "barcode",
  "SCAN_BARCODE1",
  "EXTRA_BARCODE_DECODING_DATA",
  "scannerdata",
  "com.symbol.datawedge.data_string",
];

class BarcodeLaser {
  constructor() {
    this._emitter = null;
    this._listeners = new Set();
    this._errorListeners = new Set();
    this._isStarted = false;
  }

  _getEmitter() {
    if (!this._emitter) {
      if (Platform.OS !== "android") {
        return null;
      }
      this._emitter = new NativeEventEmitter(NativeBarcodeLaser);
    }
    return this._emitter;
  }

  isAvailable() {
    if (Platform.OS !== "android") return Promise.resolve(false);
    if (typeof NativeBarcodeLaser.isAvailable !== "function") return Promise.resolve(false);
    return NativeBarcodeLaser.isAvailable();
  }

  configure(options = {}) {
    if (Platform.OS !== "android") return Promise.resolve(false);
    const config = {
      mode: options.mode || "broadcast",
      actions: Array.isArray(options.actions) && options.actions.length > 0 ? options.actions : DEFAULT_INTENT_ACTIONS,
      extras: Array.isArray(options.extras) && options.extras.length > 0 ? options.extras : DEFAULT_INTENT_EXTRAS,
      beepOnSuccess: options.beepOnSuccess !== false,
      vibrateOnSuccess: !!options.vibrateOnSuccess,
      vibrateDurationMs: typeof options.vibrateDurationMs === "number" ? options.vibrateDurationMs : 60,
      stripWhitespace: options.stripWhitespace !== false,
      minLength: typeof options.minLength === "number" ? options.minLength : 1,
      maxLength: typeof options.maxLength === "number" ? options.maxLength : 0,
      debounceMs: typeof options.debounceMs === "number" ? options.debounceMs : 50,
    };
    return NativeBarcodeLaser.configure(config);
  }

  start() {
    if (Platform.OS !== "android") return Promise.resolve(false);
    return NativeBarcodeLaser.start().then((res) => {
      this._isStarted = true;
      return res;
    });
  }

  stop() {
    if (Platform.OS !== "android") return Promise.resolve(false);
    return NativeBarcodeLaser.stop().then((res) => {
      this._isStarted = false;
      return res;
    });
  }

  isStarted() {
    return this._isStarted;
  }

  trigger() {
    if (Platform.OS !== "android") return Promise.resolve(false);
    if (typeof NativeBarcodeLaser.trigger !== "function") return Promise.resolve(false);
    return NativeBarcodeLaser.trigger();
  }

  stopTrigger() {
    if (Platform.OS !== "android") return Promise.resolve(false);
    if (typeof NativeBarcodeLaser.stopTrigger !== "function") return Promise.resolve(false);
    return NativeBarcodeLaser.stopTrigger();
  }

  beep() {
    if (Platform.OS !== "android") return Promise.resolve(false);
    if (typeof NativeBarcodeLaser.beep !== "function") return Promise.resolve(false);
    return NativeBarcodeLaser.beep();
  }

  vibrate(durationMs = 60) {
    if (Platform.OS !== "android") return Promise.resolve(false);
    if (typeof NativeBarcodeLaser.vibrate !== "function") return Promise.resolve(false);
    return NativeBarcodeLaser.vibrate(durationMs);
  }

  getDeviceInfo() {
    if (Platform.OS !== "android") return Promise.resolve({});
    if (typeof NativeBarcodeLaser.getDeviceInfo !== "function") return Promise.resolve({});
    return NativeBarcodeLaser.getDeviceInfo();
  }

  injectScan(data, type) {
    if (Platform.OS !== "android") return Promise.resolve(false);
    if (typeof NativeBarcodeLaser.injectScan !== "function") return Promise.resolve(false);
    return NativeBarcodeLaser.injectScan(String(data ?? ""), type ?? null);
  }

  addListener(callback) {
    if (typeof callback !== "function") {
      throw new Error("BarcodeLaser.addListener expects a function");
    }
    const emitter = this._getEmitter();
    if (!emitter) {
      return { remove: () => {} };
    }
    const sub = emitter.addListener(NATIVE_EVENT, callback);
    this._listeners.add(sub);
    return {
      remove: () => {
        sub.remove();
        this._listeners.delete(sub);
      },
    };
  }

  addErrorListener(callback) {
    if (typeof callback !== "function") {
      throw new Error("BarcodeLaser.addErrorListener expects a function");
    }
    const emitter = this._getEmitter();
    if (!emitter) {
      return { remove: () => {} };
    }
    const sub = emitter.addListener(ERROR_EVENT, callback);
    this._errorListeners.add(sub);
    return {
      remove: () => {
        sub.remove();
        this._errorListeners.delete(sub);
      },
    };
  }

  removeAllListeners() {
    this._listeners.forEach((s) => s.remove());
    this._errorListeners.forEach((s) => s.remove());
    this._listeners.clear();
    this._errorListeners.clear();
  }
}

const instance = new BarcodeLaser();
instance.DEFAULT_INTENT_ACTIONS = DEFAULT_INTENT_ACTIONS;
instance.DEFAULT_INTENT_EXTRAS = DEFAULT_INTENT_EXTRAS;
instance.SCAN_EVENT = NATIVE_EVENT;
instance.ERROR_EVENT = ERROR_EVENT;

export default instance;
