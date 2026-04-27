// IScanInterface.aidl
package com.sunmi.scanner;

import android.view.KeyEvent;

interface IScanInterface {
    /**
     * sendKeyEvent to trigger scan
     * key.getAction()==KeyEvent.ACTION_UP triggers start scan
     * key.getAction()==KeyEvent.ACTION_DOWN triggers stop scan
     */
    void sendKeyEvent(in KeyEvent key);

    /**
     * Start scanning
     */
    void scan();

    /**
     * Stop scanning
     */
    void stop();

    /**
     * Get scanner model type
     * 100-->NONE
     * 101-->P2Lite
     * 102-->l2-newland
     * 103-->l2-zebra
     */
    int getScannerModel();
}
