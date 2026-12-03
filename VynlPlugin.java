package com.jakob.cover;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.MediaStore.Downloads;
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
        boolean toDownloads = "downloads".equals(call.getString("dest", "pictures"));
        if (data == null) {
            call.reject("no data");
            return;
        }
        try {
            byte[] bytes = Base64.decode(data, Base64.DEFAULT);
            if (toDownloads && Build.VERSION.SDK_INT < 29) {
                call.reject("downloads need Android 10+");
                return;
            }
            ContentValues v = new ContentValues();
            v.put(MediaStore.Images.Media.DISPLAY_NAME, name);
            v.put(MediaStore.Images.Media.MIME_TYPE, mime);
            if (Build.VERSION.SDK_INT >= 29) {
                v.put(MediaStore.MediaColumns.RELATIVE_PATH, (toDownloads ? Environment.DIRECTORY_DOWNLOADS : Environment.DIRECTORY_PICTURES) + "/Vynl");
                v.put(MediaStore.MediaColumns.IS_PENDING, 1);
            }
            ContentResolver r = getContext().getContentResolver();
            Uri u = r.insert(toDownloads ? Downloads.EXTERNAL_CONTENT_URI : MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
            if (u == null) {
                call.reject("insert failed");
                return;
            }
            OutputStream os = r.openOutputStream(u);
            if (os == null) {
                call.reject("could not open output stream");
                return;
            }
            os.write(bytes);
            os.flush();
            os.close();
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues f = new ContentValues();
                f.put(MediaStore.MediaColumns.IS_PENDING, 0);
                r.update(u, f, null, null);
            }
            JSObject ret = new JSObject();
            ret.put("uri", u.toString());
            call.resolve(ret);
        } catch (Throwable e) {
            call.reject(e.getClass().getSimpleName() + ": " + e.getMessage());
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
