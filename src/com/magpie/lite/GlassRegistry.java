package com.magpie.lite;

import android.view.View;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** 记录所有玻璃控件，滚动时统一重绘，让玻璃里显示的是当前背后的背景而不是旧缓存。 */
public class GlassRegistry {
    private static final List<WeakReference<View>> views = new ArrayList<>();

    public static void register(View v) {
        synchronized (views) {
            views.add(new WeakReference<>(v));
        }
    }

    public static void invalidateAll() {
        synchronized (views) {
            Iterator<WeakReference<View>> it = views.iterator();
            while (it.hasNext()) {
                View v = it.next().get();
                if (v == null) {
                    it.remove();
                } else {
                    v.invalidate();
                }
            }
        }
    }
}
