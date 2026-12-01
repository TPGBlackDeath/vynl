package com.jakob.cover;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

import java.io.OutputStream;

@CapacitorPlugin(name = "Vynl")
public class VynlPlugin extends Plugin {
    private static String pending = null;
    private static VynlPlugin instance = null;

    @Override
    public void load() {
        instance = this;
    }

    @PluginMethod
    public void saveImage(PluginCall call) {
        String data = call.getString("data");
        String name = call.getString("name", "cover.png");
        String mime = call.getString("mime", "image/png");
        if (data == null) {
            call.reject("no data");
            return;
        }
        try {
            byte[] bytes = Base64.decode(data, Base64.DEFAULT);
            ContentValues v = new ContentValues();
            v.put(MediaStore.Images.Media.DISPLAY_NAME, name);
            v.put(MediaStore.Images.Media.MIME_TYPE, mime);
            if (Build.VERSION.SDK_INT >= 29) {
                v.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Vynl");
                v.put(MediaStore.Images.Media.IS_PENDING, 1);
            }
            ContentResolver r = getContext().getContentResolver();
            Uri u = r.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
            if (u == null) {
                call.reject("insert failed");
                return;
            }
            OutputStream os = r.openOutputStream(u);
            os.write(bytes);
            os.close();
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues f = new ContentValues();
                f.put(MediaStore.Images.Media.IS_PENDING, 0);
                r.update(u, f, null, null);
            }
            JSObject ret = new JSObject();
            ret.put("uri", u.toString());
            call.resolve(ret);
        } catch (Exception e) {
            call.reject(String.valueOf(e.getMessage()));
        }
    }

    @PluginMethod
    public void getSharedText(PluginCall call) {
        JSObject o = new JSObject();
        o.put("text", pending == null ? "" : pending);
        pending = null;
        call.resolve(o);
    }

    public static void onShared(String text) {
        pending = text;
        if (instance != null) {
            JSObject o = new JSObject();
            o.put("text", text);
            instance.notifyListeners("shared", o, true);
        }
    }
}
