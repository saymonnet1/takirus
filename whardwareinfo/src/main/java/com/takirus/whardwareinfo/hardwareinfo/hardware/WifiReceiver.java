package com.takirus.whardwareinfo.hardwareinfo.hardware;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.TrafficStats;

import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketAddress;

import com.takirus.framework.common.Log;
import com.takirus.framework.common.MessageFactory;
import com.takirus.framework.interfaces.ILogger;
import com.takirus.common.messages.MessageBus;

import com.takirus.whardwareinfo.R;
import com.takirus.whardwareinfo.hardwareinfo.preferences.PreferencesHelper;

public class WifiReceiver extends BroadcastReceiver {

    static Context mContext;
    static int prevType = ConnectivityManager.TYPE_DUMMY;

    static long startWIFI = 0;

    /** Network changes come through a callback: CONNECTIVITY_ACTION is deprecated. */
    private static ConnectivityManager.NetworkCallback netCallback;
    static long startMOBILE = 0;

    private static ILogger logger = Log.Instance();
    

    public static void init(Context context){
        try {
            mContext = context;
            
            long total = TrafficStats.getTotalRxBytes() + TrafficStats.getTotalTxBytes();
            startMOBILE = TrafficStats.getMobileRxBytes() + TrafficStats.getMobileTxBytes();
            startWIFI = (total - startMOBILE);
        }catch (Exception e){
            logger.error(e);
        }

    }

    public static void destroy(){
        stop();
        mContext = null;
    }

    /** Starts listening for network changes (Wi-Fi, mobile, VPN, offline). */
    public static void start(Context context) {
        mContext = context;
        ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null || netCallback != null) return;

        netCallback = new ConnectivityManager.NetworkCallback() {
            @Override public void onAvailable(android.net.Network network) { reportChange(); }
            @Override public void onLost(android.net.Network network) { reportChange(); }
            @Override public void onCapabilitiesChanged(android.net.Network network,
                                                       android.net.NetworkCapabilities caps) {
                reportChange();
            }
        };
        try {
            cm.registerDefaultNetworkCallback(netCallback);
        } catch (Exception e) {
            logger.error(e);
            netCallback = null;
        }
    }

    public static void stop() {
        if (mContext == null || netCallback == null) return;
        try {
            ConnectivityManager cm = (ConnectivityManager) mContext.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm != null) cm.unregisterNetworkCallback(netCallback);
        } catch (Exception ignored) { }
        netCallback = null;
    }

    /** Publishes a message only when the connection type actually changed. */
    private static void reportChange() {
        if (mContext == null || !PreferencesHelper.getNotifyConnection()) return;

        ConnectivityManager cm = (ConnectivityManager) mContext.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) return;

        int type = ConnectivityManager.TYPE_DUMMY;
        try {
            android.net.Network network = cm.getActiveNetwork();
            if (network != null) {
                android.net.NetworkCapabilities caps = cm.getNetworkCapabilities(network);
                if (caps != null) {
                    if (caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI)) type = ConnectivityManager.TYPE_WIFI;
                    else if (caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR)) type = ConnectivityManager.TYPE_MOBILE;
                    else if (caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN)) type = ConnectivityManager.TYPE_VPN;
                    else if (caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET)) type = ConnectivityManager.TYPE_ETHERNET;
                    else if (caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_BLUETOOTH)) type = ConnectivityManager.TYPE_BLUETOOTH;
                }
            }
        } catch (Exception e) {
            logger.error(e);
        }

        if (prevType == ConnectivityManager.TYPE_DUMMY) {
            prevType = type;   // first reading is the baseline
            return;
        }
        if (prevType == type) return;

        prevType = type;
        String info = type == ConnectivityManager.TYPE_DUMMY
                ? mContext.getString(R.string.whi_msg_connection_none)
                : getConInfo(type);
        com.takirus.common.FileLog.append("motion.log", new java.text.SimpleDateFormat(
                "yyyy-MM-dd HH:mm:ss.SSS", java.util.Locale.US).format(new java.util.Date())
                + " whi connection notify: " + info.replace("\n", " ") + "\n");
        MessageBus.publish(MessageFactory.GetMessageSendText(
                mContext.getString(R.string.whi_msg_connection_changed) + "\n" + info));
    }


    @Override
    public void onReceive(Context context, Intent intent) {
        if (!PreferencesHelper.getNotifyConnection())
            return;

        ConnectivityManager conMan = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        if(conMan != null) {
            NetworkInfo netInfo = conMan.getActiveNetworkInfo();
            if (netInfo != null) {
                sendPowerState(netInfo.getType());
            }
        }
    }


    private void sendPowerState(int type){
        if(prevType != type) {
            if (prevType != ConnectivityManager.TYPE_DUMMY) {
                String info = "none";
                try{
                    info = getConInfo(type);
                }
                catch (Exception e){
                    logger.error(e);
                }

                String msg = mContext.getString(R.string.whi_msg_connection_changed) + "\n" + info;
                MessageBus.publish(MessageFactory.GetMessageSendText(msg));
            }
            prevType =type;
        }
    }

    public static String getConInfo(){
        if(mContext == null)
            return "";

        ConnectivityManager conMan = (ConnectivityManager) mContext.getSystemService(Context.CONNECTIVITY_SERVICE);
        NetworkInfo netInfo = conMan.getActiveNetworkInfo();
        if (netInfo!= null)
            return  getConInfo(netInfo.getType());
        else
            return "";
    }

    public static String getConInfo(int type){
        if (mContext == null)
            return  "";

        String tp = "???";
        if (type == ConnectivityManager.TYPE_WIFI)
            tp = "wifi";
        else if (type == ConnectivityManager.TYPE_BLUETOOTH)
            tp = "bluetooth";
        else if (type == ConnectivityManager.TYPE_MOBILE)
            tp = "mobile";
        else if (type == ConnectivityManager.TYPE_ETHERNET)
            tp = "ethernet";
        else if (type == ConnectivityManager.TYPE_VPN)
            tp = "vpn";


        long total = TrafficStats.getTotalRxBytes() + TrafficStats.getTotalTxBytes();
        long mobileTotal =  TrafficStats.getMobileRxBytes() + TrafficStats.getMobileTxBytes();
        long wifiTotal = total - mobileTotal;

        mobileTotal -= startMOBILE;
        wifiTotal -= startWIFI;

        return mContext.getString(R.string.whi_msg_connection_current) + " : " + tp +
                (wifiTotal > 0 ? "\r\n  wifi : " + bytesToSize(wifiTotal) : "") +
                (mobileTotal > 0 ? "\r\n  mobile : " + bytesToSize(mobileTotal) : "")
                ;
    }

    public static String bytesToSize(long bytes) {
        StringBuilder sb = new StringBuilder();

        if (bytes>=1073741824){
            long gb = bytes/1073741824;
            sb.append(gb + " Gb; ");
            bytes -= (gb*1073741824);
        }

        if (bytes>=1048576){
            long mb = bytes/1048576;
            sb.append(mb + " Mb; ");
            bytes -= (mb*1048576);
        }

        if (bytes>=1024){
            long kb = bytes/1024;
            sb.append(kb + " Kb; ");
            bytes -= (kb*1024);
        }

        sb.append(bytes + " bytes");

        return sb.toString();

    }

    private boolean isNetworkConnected(Context c) {
        ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);

        return cm.getActiveNetworkInfo() != null;
    }

    public boolean isOnline() {
        try {
            int timeoutMs = 1500;
            Socket sock = new Socket();
            SocketAddress sockaddr = new InetSocketAddress("8.8.8.8", 53);

            sock.connect(sockaddr, timeoutMs);
            sock.close();

            return true;
        } catch (Exception e) { return false; }
    }

}
