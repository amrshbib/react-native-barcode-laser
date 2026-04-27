declare module "@amrshbib/react-native-barcode-laser" {
  export type ScanMode = "broadcast" | "wedge" | "auto";

  export interface BarcodeLaserConfig {
    mode?: ScanMode;
    actions?: string[];
    extras?: string[];
    beepOnSuccess?: boolean;
    vibrateOnSuccess?: boolean;
    vibrateDurationMs?: number;
    stripWhitespace?: boolean;
    minLength?: number;
    maxLength?: number;
    debounceMs?: number;
  }

  export interface ScanEvent {
    data: string;
    type?: string;
    source: "broadcast" | "wedge" | "manual";
    action?: string;
    extra?: string;
    timestamp: number;
  }

  export interface ScanErrorEvent {
    code: string;
    message: string;
  }

  export interface DeviceInfo {
    manufacturer?: string;
    model?: string;
    brand?: string;
    sdkInt?: number;
    isSunmi?: boolean;
    isZebra?: boolean;
    isHoneywell?: boolean;
    isChainway?: boolean;
    isUrovo?: boolean;
  }

  export interface Subscription {
    remove(): void;
  }

  export interface BarcodeLaserAPI {
    DEFAULT_INTENT_ACTIONS: string[];
    DEFAULT_INTENT_EXTRAS: string[];
    SCAN_EVENT: string;
    ERROR_EVENT: string;

    isAvailable(): Promise<boolean>;
    configure(options?: BarcodeLaserConfig): Promise<boolean>;
    start(): Promise<boolean>;
    stop(): Promise<boolean>;
    isStarted(): boolean;
    trigger(): Promise<boolean>;
    stopTrigger(): Promise<boolean>;
    beep(): Promise<boolean>;
    vibrate(durationMs?: number): Promise<boolean>;
    getDeviceInfo(): Promise<DeviceInfo>;
    injectScan(data: string, type?: string | null): Promise<boolean>;
    addListener(cb: (event: ScanEvent) => void): Subscription;
    addErrorListener(cb: (event: ScanErrorEvent) => void): Subscription;
    removeAllListeners(): void;
  }

  export interface UseBarcodeLaserOptions {
    autoStart?: boolean;
    onScan?: (event: ScanEvent) => void;
    onError?: (event: ScanErrorEvent) => void;
    configure?: BarcodeLaserConfig;
  }

  export interface UseBarcodeLaserReturn {
    available: boolean | null;
    started: boolean;
    lastScan: ScanEvent | null;
    error: ScanErrorEvent | null;
    start(): Promise<boolean>;
    stop(): Promise<boolean>;
    trigger(): Promise<boolean>;
    stopTrigger(): Promise<boolean>;
    scan(): Promise<ScanEvent>;
    beep(): Promise<boolean>;
    vibrate(durationMs?: number): Promise<boolean>;
    injectScan(data: string, type?: string | null): Promise<boolean>;
    configure(options?: BarcodeLaserConfig): Promise<boolean>;
  }

  export const useBarcodeLaser: (options?: UseBarcodeLaserOptions) => UseBarcodeLaserReturn;
  export const BarcodeLaser: BarcodeLaserAPI;
  const _default: BarcodeLaserAPI;
  export default _default;
}
