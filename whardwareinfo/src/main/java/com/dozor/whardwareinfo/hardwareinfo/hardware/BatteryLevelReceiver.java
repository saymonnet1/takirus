package com.dozor.whardwareinfo.hardwareinfo.hardware;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.BatteryManager;
import android.os.Build;

import java.util.Calendar;

import com.dozor.framework.common.Log;
import com.dozor.framework.common.MessageFactory;
import com.dozor.framework.interfaces.ILogger;
import com.dozor.common.messages.MessageBus;
import com.dozor.whardwareinfo.R;
import com.dozor.whardwareinfo.hardwareinfo.preferences.PreferencesHelper;

public class BatteryLevelReceiver extends BroadcastReceiver {

    static final int _NO_VALUE = -100;

    static final int _MIN_INTERVAL = 3 * 60 * 1000;

    static Context mContext;

    static float mLevel = _NO_VALUE;

    static float mTemp = _NO_VALUE;

    static int mBatStatus = _NO_VALUE;

    static int mVoltageMillivolts = _NO_VALUE;

    static int mHealth = _NO_VALUE;

    static long _lastPowerMinPrw = _MIN_INTERVAL;

    static float lastLevel = 100;
    static boolean levelInitialized = false;

    
    private static ILogger logger = Log.Instance();

    public static void init(Context context){
        mContext = context;
        
    }

    public  static  void destroy(){
        mContext = null;
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        mContext = context;

        String action = intent.getAction();

        int val = intent.getIntExtra(BatteryManager.EXTRA_STATUS, _NO_VALUE);
        if(val != _NO_VALUE)
            mBatStatus = val;

        float valf = ((float) (intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, _NO_VALUE)));

        if(valf != _NO_VALUE)
            mTemp = valf / 10f;

        val = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, _NO_VALUE);

        boolean levelChange = val != mLevel;

        if(val != _NO_VALUE)
            mLevel = val;

        val = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE,_NO_VALUE);

        if(val != _NO_VALUE)
            mVoltageMillivolts = val;

        val = intent.getIntExtra(BatteryManager.EXTRA_HEALTH, _NO_VALUE);
        if(val != _NO_VALUE)
            mHealth = val;


        if(action.equals(Intent.ACTION_POWER_CONNECTED)) {
            mBatStatus = BatteryManager.BATTERY_STATUS_CHARGING;

            if(PreferencesHelper.getNotifyPower())
                sendPowerState();

        }
        else if(action.equals(Intent.ACTION_POWER_DISCONNECTED)) {
            mBatStatus = BatteryManager.BATTERY_STATUS_NOT_CHARGING;
            if(PreferencesHelper.getNotifyPower())
                sendPowerState();
        }
        if(action.equals(Intent.ACTION_BATTERY_LOW)) {
            if( Calendar.getInstance().getTimeInMillis() - _lastPowerMinPrw > _MIN_INTERVAL
                   && levelChange && PreferencesHelper.getNotifyPower())
                sendPowerMinLevel();

            _lastPowerMinPrw = Calendar.getInstance().getTimeInMillis();
        }

        // Every ten percent on the way down: 90, 80, 70 ... The threshold is the
        // rounded-down level, so a device that reports 89 still reports "80%".
        if(mLevel != _NO_VALUE && mLevel >= 0 && PreferencesHelper.getNotifyPower()) {
            int bucket = ((int) mLevel) / 10 * 10;
            if (!levelInitialized) {
                // First reading after a start is the baseline, not a drop.
                lastLevel = bucket;
                levelInitialized = true;
            }
            if (bucket >= 10 && bucket <= 90 && bucket < lastLevel) {
                sendPowerProc(bucket);
                lastLevel = bucket;
            } else if (bucket > lastLevel) {
                lastLevel = bucket;   // charging: remember the new level
            }
        }

    }

    private void sendPowerMinLevel(){
        String msg = mContext.getString(R.string.whi_msg_bat_low);
        MessageBus.publish(MessageFactory.GetMessageSendText(msg));
    }

    private static void sendPowerState(){
        MessageBus.publish(MessageFactory.GetMessageSendText(getBatInfo()));
    }

    private void sendPowerProc(float level){
        String msg = mContext.getString(R.string.whi_msg_bat_pct, (int) level);
        MessageBus.publish(MessageFactory.GetMessageSendText(msg));
    }

    public static String getBatInfo(){
        if (mContext == null)
            return "";

        String startStr = "\n  ";

        StringBuilder sb = new StringBuilder();

        sb.append( mContext.getString(R.string.whi_msg_battery));

        if(mBatStatus == BatteryManager.BATTERY_STATUS_FULL)
            sb.append(startStr + mContext.getString(R.string.whi_msg_power_full));
        else if (mBatStatus == BatteryManager.BATTERY_STATUS_CHARGING)
            sb.append(startStr + mContext.getString(R.string.whi_msg_power_on));
        else if (mBatStatus == BatteryManager.BATTERY_STATUS_DISCHARGING || mBatStatus == BatteryManager.BATTERY_STATUS_NOT_CHARGING)
            sb.append(startStr + mContext.getString(R.string.whi_msg_power_off));

        if(mHealth != _NO_VALUE)
            sb.append(startStr + mContext.getString(R.string.whi_msg_bat_haelth) + " : " + getHelathStr(mHealth));

        if(mTemp != _NO_VALUE)
            sb.append(startStr + mContext.getString(R.string.whi_msg_bat_temperature) + " : " + mTemp);

        if(mLevel != _NO_VALUE)
            sb.append(startStr + mContext.getString(R.string.whi_msg_bat_level) + " : " + mLevel);

        if(mVoltageMillivolts != _NO_VALUE) {
            // Two very different behaviours exist in the wild:
            //   * most devices put millivolts into EXTRA_VOLTAGE (3876 -> 3.876 V);
            //   * some OEM builds put whole volts (3), because the value is an int
            //     and the fraction never leaves the driver. Printing "3.000 V" then
            //     pretends to a precision the platform does not provide, so whole
            //     volts are printed as a whole number.
            String voltage;
            if (mVoltageMillivolts > 100) {
                voltage = String.format(java.util.Locale.US, "%.3f V", mVoltageMillivolts / 1000.0);
            } else {
                voltage = mVoltageMillivolts + " V";
            }
            sb.append(startStr + mContext.getString(R.string.whi_msg_bat_voltage) + " : " + voltage);
        }

        try {
            String cc = getBatteryCapacity(mContext);
            if (!cc.equals(""))
                sb.append(startStr + cc);
        }catch (Exception e)
        {
            logger.error(e);
        }

        return sb.toString();

    }


    static String getHelathStr(int h){
        String result = "";
        if(h == BatteryManager.BATTERY_HEALTH_COLD)
            result = "COLD";
        else if(h == BatteryManager.BATTERY_HEALTH_DEAD)
            result = "DEAD";
        else if(h == BatteryManager.BATTERY_HEALTH_GOOD)
            result = "GOOD";
        else if(h == BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE)
            result = "OVER VOLTAGE";
        else if(h == BatteryManager.BATTERY_HEALTH_OVERHEAT)
            result = "OVERHEAT";
        else if(h == BatteryManager.BATTERY_HEALTH_UNKNOWN)
            result = "UNKNOWN";
        else if(h == BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE)
            result = "UNSPECIFIED FAILURE";

        return result;
    }

    public static String getBatteryCapacity(Context ctx) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            BatteryManager mBatteryManager = (BatteryManager) ctx.getSystemService(Context.BATTERY_SERVICE);
            Long chargeCounter = mBatteryManager.getLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER);
            Long capacity = mBatteryManager.getLongProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);

            if (chargeCounter != null && chargeCounter > 0) {
                long chargeMah = chargeCounter / 1000;          // uAh -> mAh
                long percent = capacity == null ? -1 : capacity;

                if (percent > 0) {
                    long fullMah = Math.round(chargeMah * 100.0 / percent);
                    return chargeMah + " mAh / " + fullMah + " mAh (" + percent + "%)";
                }
                return chargeMah + " mAh";
            }
        }

        return "";
    }

}
