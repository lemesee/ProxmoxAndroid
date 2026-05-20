/**
 * Binder 包装类，用于跨 Activity 传递 PveClient 对象
 *
 * @author wei
 */
package com.xsoft.virtualmonitor;

import android.os.Binder;
import android.os.IBinder;

import com.xsoft.pve.PveClient;

public class ObjectWrapperForBinder extends Binder {
    private final PveClient mData;

    public ObjectWrapperForBinder(PveClient data) {
        mData = data;
    }

    public PveClient getData() {
        return mData;
    }
}
