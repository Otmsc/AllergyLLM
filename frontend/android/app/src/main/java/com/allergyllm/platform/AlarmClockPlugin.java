package com.allergyllm.platform;

import android.content.Context;
import android.content.Intent;
import android.provider.AlarmClock;

import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import org.json.JSONObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

import java.util.ArrayList;
import java.util.Calendar;

/**
 * 一键设置手机闹钟（DEC-105 安卓端）。
 * <p>
 * 使用系统时钟的公开 Intent（AlarmClock.ACTION_SET_ALARM）：
 * - EXTRA_SKIP_UI=true 时尽量不进入时钟界面直接创建闹钟；
 * - 同时附带 EXTRA_DAYS（周日..周六）请求「每天重复」，部分厂商时钟会忽略该字段而只建单次闹钟，
 *   因此返回的 message 提示用户到「时钟」App 核对重复设置。
 * 需要清单中的 com.android.alarm.permission.SET_ALARM 权限（普通权限，安装即授予）。
 */
@CapacitorPlugin(name = "AlarmClock")
public class AlarmClockPlugin extends Plugin {

    @PluginMethod
    public void setAlarms(PluginCall call) {
        JSArray times = call.getArray("times");
        String label = call.getString("label", "用药提醒");
        if (times == null || times.length() == 0) {
            call.reject("缺少时间点");
            return;
        }
        Context context = getContext();
        ArrayList<Integer> days = new ArrayList<>();
        for (int day = Calendar.SUNDAY; day <= Calendar.SATURDAY; day++) {
            days.add(day);
        }
        int count = 0;
        for (int i = 0; i < times.length(); i++) {
            try {
                JSONObject item = times.optJSONObject(i);
                if (item == null) {
                    continue;
                }
                int hour = item.optInt("hour", -1);
                int minutes = item.optInt("minutes", -1);
                if (hour < 0 || hour > 23 || minutes < 0 || minutes > 59) {
                    continue;
                }
                Intent intent = new Intent(AlarmClock.ACTION_SET_ALARM);
                intent.putExtra(AlarmClock.EXTRA_HOUR, hour);
                intent.putExtra(AlarmClock.EXTRA_MINUTES, minutes);
                intent.putExtra(AlarmClock.EXTRA_MESSAGE, label);
                intent.putExtra(AlarmClock.EXTRA_SKIP_UI, true);
                intent.putIntegerArrayListExtra(AlarmClock.EXTRA_DAYS, days);
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                if (intent.resolveActivity(context.getPackageManager()) == null) {
                    continue;
                }
                context.startActivity(intent);
                count++;
            } catch (Exception ignored) {
                // 单个时间点失败不影响其余时间点
            }
        }
        JSObject ret = new JSObject();
        ret.put("count", count);
        ret.put("repeated", true);
        ret.put("message", "已写入 " + count + " 个闹钟，请到手机「时钟」App 核对时间与重复设置");
        call.resolve(ret);
    }
}
