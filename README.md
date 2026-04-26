# React Native Barcode Laser

[![npm version](https://badge.fury.io/js/@amrshbib/react-native-barcode-laser.svg)](https://badge.fury.io/js/@amrshbib/react-native-barcode-laser)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](https://opensource.org/licenses/MIT)
[![React Native](https://img.shields.io/badge/React%20Native-0.70%2B-blue.svg)](https://reactnative.dev/)

A powerful React Native bridge for **Android handheld laser/infrared barcode scanners**. This package integrates directly with physical scan engines (not cameras) for enterprise PDA devices like Sunmi, Zebra, Honeywell, Chainway, and Urovo.

## ✨ Features

- 🚀 **Hardware Native**: Zero-latency capture via native Android Broadcast Intents.
- 📡 **OEM Support**: Pre-configured for Sunmi, Zebra (DataWedge), Honeywell, Newland, Chainway, and more.
- 🏗️ **Dual Mode**: Supports both **Broadcast Intent** (API) and **Keyboard Wedge** modes.
- 🎣 **React Hook**: Easy-to-use `useBarcodeLaser` hook for functional state management.
- 🔔 **Feedback System**: Built-in support for native beeps and vibrations on successful scans.
- 📝 **TypeScript**: Complete TypeScript support with comprehensive type definitions.
- 🛠️ **Customizable**: Configure custom intent actions, extra keys, debounce, and length filtering.
- 🔍 **Device Detection**: Automatic detection of manufacturer and device capabilities.

## 📦 Installation

```bash
npm install @amrshbib/react-native-barcode-laser
# or
yarn add @amrshbib/react-native-barcode-laser
```

### Android Configuration

Since this package uses native modules, Android autolinking handles the heavy lifting. After installation, rebuild your project:

```bash
cd android && ./gradlew clean && cd ..
npx react-native run-android
```

> **Note**: This package is Android-only as it targets handheld hardware scanners. iOS calls will return safe defaults (e.g., `isAvailable() -> false`).

## 🚀 Quick Start

### Using the Hook (Recommended)

```javascript
import { useBarcodeLaser } from "@amrshbib/react-native-barcode-laser";

const ScannerScreen = () => {
  const { lastScan, started, available } = useBarcodeLaser({
    autoStart: true,
    onScan: (event) => {
      console.log("Scanned:", event.data, "Type:", event.type);
    },
    configure: {
      beepOnSuccess: true,
      vibrateOnSuccess: false,
    }
  });

  if (!available) return <Text>Hardware scanner not found</Text>;

  return (
    <View>
      <Text>Scanner Status: {started ? "Active" : "Stopped"}</Text>
      <Text>Barcode: {lastScan?.data}</Text>
    </View>
  );
};
```

### Using the Imperative API

```javascript
import BarcodeLaser from "@amrshbib/react-native-barcode-laser";

// Start the listener
const initScanner = async () => {
  await BarcodeLaser.configure({ mode: 'broadcast' });
  await BarcodeLaser.start();
  
  const sub = BarcodeLaser.addListener((event) => {
    alert(`Scanned: ${event.data}`);
  });
};

// Stop the listener
const cleanup = () => {
  BarcodeLaser.stop();
  BarcodeLaser.removeAllListeners();
};
```

## 📖 API Reference

### `BarcodeLaser.configure(options)`

Sets global configuration for the scanner hardware and event processing.

**Options Mapping:**

| Property | Type | Default | Description |
| :--- | :--- | :--- | :--- |
| `mode` | `string` | `'broadcast'` | `'broadcast'`, `'wedge'`, or `'auto'` |
| `beepOnSuccess` | `boolean` | `true` | Play system beep on scan |
| `vibrateOnSuccess`| `boolean` | `false` | Vibrate on scan |
| `actions` | `string[]` | (OEM Defaults) | List of intent actions to listen for |
| `extras` | `string[]` | (OEM Defaults) | List of intent extra keys for data |
| `debounceMs` | `number` | `50` | Prevents rapid-fire duplicate scans |
| `stripWhitespace` | `boolean` | `true` | Trims results automatically |

### `BarcodeLaser.start()` / `stop()`

Enables or disables the hardware listener. 

**Returns:** `Promise<boolean>`

### `BarcodeLaser.trigger()`

Programmatically triggers the physical laser/infrared beam (on supported devices).

### `BarcodeLaser.getDeviceInfo()`

Returns metadata about the handheld device.

**Returns:** `Promise<{ manufacturer: string, model: string, isHandheld: boolean }>`

## 🔧 Platform Setup & OEM Config

### Sunmi L2s Pro / L3
1. Open **Scanner Settings** on the device.
2. Output Mode: **Output via API** (or Broadcast).
3. Ensure Action is `com.sunmi.scanner.ACTION_DATA_CODE_RECEIVED`.
4. Ensure Extra is `data`.

### Zebra (DataWedge)
1. Open **DataWedge** app.
2. Select your profile (usually `Profile0`).
3. Intent Output: **Enabled**.
4. Intent Action: `com.symbol.datawedge.api.RESULT_ACTION`.
5. Intent Delivery: **Broadcast Intent**.

## 🎯 Use Cases

- 📦 **Inventory Management**: Rapid stock-taking in warehouses.
- 🚚 **Logistics & Delivery**: Scanning waybills and tracking IDs on the go.
- 🛒 **Retail/POS**: Integrated scanning for mobile point-of-sale systems.
- 🏥 **Healthcare**: Scanning patient wristbands or medication labels.

## 📱 Example Implementation

```javascript
import React, { useState } from "react";
import { View, Text, StyleSheet, FlatList } from "react-native";
import { useBarcodeLaser } from "@amrshbib/react-native-barcode-laser";

const App = () => {
  const [scans, setScans] = useState([]);

  useBarcodeLaser({
    onScan: (event) => {
      setScans(prev => [event, ...prev.slice(0, 19)]);
    },
    configure: { beepOnSuccess: true }
  });

  return (
    <View style={styles.container}>
      <Text style={styles.header}>Laser Scanner Demo</Text>
      
      <FlatList
        data={scans}
        keyExtractor={item => item.timestamp.toString()}
        renderItem={({ item }) => (
          <View style={styles.item}>
            <Text style={styles.barcode}>{item.data}</Text>
            <Text style={styles.type}>{item.type || 'Unknown Type'}</Text>
          </View>
        )}
      />
    </View>
  );
};

const styles = StyleSheet.create({
  container: { flex: 1, backgroundColor: '#f5f5f5', padding: 20 },
  header: { fontSize: 22, fontWeight: 'bold', marginBottom: 20 },
  item: { padding: 15, backgroundColor: 'white', borderRadius: 10, marginBottom: 10 },
  barcode: { fontSize: 18, color: '#333' },
  type: { fontSize: 12, color: '#666' }
});

export default App;
```

## 📋 Requirements

- React Native 0.70+
- Android API 21+ (Lollipop)
- Kotlin support enabled in `android/build.gradle`

## 🤝 Contributing

Contributions are welcome! If you have a specific handheld device that requires a new default intent, please submit a PR.

## 📄 License

The MIT License

Copyright (c) 2024 Amr Shbib <amr.shbib@gmail.com>
