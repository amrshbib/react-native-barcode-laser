"use strict";

import { useCallback, useEffect, useRef, useState } from "react";
import BarcodeLaser from "./BarcodeLaser";

const useBarcodeLaser = (options = {}) => {
  const { autoStart = true, onScan, onError, configure } = options;

  const [available, setAvailable] = useState(null);
  const [started, setStarted] = useState(false);
  const [lastScan, setLastScan] = useState(null);
  const [error, setError] = useState(null);

  const onScanRef = useRef(onScan);
  const onErrorRef = useRef(onError);
  onScanRef.current = onScan;
  onErrorRef.current = onError;

  useEffect(() => {
    let mounted = true;
    let scanSub;
    let errSub;

    (async () => {
      const ok = await BarcodeLaser.isAvailable();
      if (!mounted) return;
      setAvailable(!!ok);

      if (configure) {
        await BarcodeLaser.configure(configure);
      }

      scanSub = BarcodeLaser.addListener((event) => {
        if (!mounted) return;
        setLastScan(event);
        if (typeof onScanRef.current === "function") onScanRef.current(event);
      });

      errSub = BarcodeLaser.addErrorListener((event) => {
        if (!mounted) return;
        setError(event);
        if (typeof onErrorRef.current === "function") onErrorRef.current(event);
      });

      if (autoStart && ok) {
        await BarcodeLaser.start();
        if (mounted) setStarted(true);
      }
    })();

    return () => {
      mounted = false;
      if (scanSub) scanSub.remove();
      if (errSub) errSub.remove();
      if (autoStart) {
        BarcodeLaser.stop().catch(() => {});
      }
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const start = useCallback(async () => {
    const res = await BarcodeLaser.start();
    setStarted(true);
    return res;
  }, []);

  const stop = useCallback(async () => {
    const res = await BarcodeLaser.stop();
    setStarted(false);
    return res;
  }, []);

  const scan = useCallback(async () => {
    return new Promise((resolve) => {
      const sub = BarcodeLaser.addListener((event) => {
        sub.remove();
        resolve(event);
      });
      BarcodeLaser.trigger();
    });
  }, []);

  return {
    available,
    started,
    lastScan,
    error,
    start,
    stop,
    scan,
    trigger: BarcodeLaser.trigger.bind(BarcodeLaser),
    stopTrigger: BarcodeLaser.stopTrigger.bind(BarcodeLaser),
    beep: BarcodeLaser.beep.bind(BarcodeLaser),
    vibrate: BarcodeLaser.vibrate.bind(BarcodeLaser),
    injectScan: BarcodeLaser.injectScan.bind(BarcodeLaser),
    configure: BarcodeLaser.configure.bind(BarcodeLaser),
  };
};

export default useBarcodeLaser;
