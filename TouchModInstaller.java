package org.rems.rsdkv5;

import android.content.Context;
import android.net.Uri;
import android.util.Log;

import androidx.documentfile.provider.DocumentFile;

import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;

public final class TouchModInstaller {
    private static final String TAG = "SonicManiaTouch";

    private TouchModInstaller() {}

    public static void install(Context context, Uri treeUri) {
        if (treeUri == null) return;
        try {
            DocumentFile root = DocumentFile.fromTreeUri(context, treeUri);
            if (root == null) return;

            DocumentFile mods = childDirectory(root, "Mods");
            DocumentFile mod = childDirectory(mods, "ManiaTouchControls");

            copyAssetTree(context, "ManiaTouchControls", mod);

            File nativeDir = new File(context.getApplicationInfo().nativeLibraryDir);
            File library = new File(nativeDir, "libManiaTouchControls.so");
            if (library.isFile()) {
                DocumentFile old = mod.findFile("libManiaTouchControls.so");
                if (old != null) old.delete();
                DocumentFile target = mod.createFile("application/octet-stream", "libManiaTouchControls.so");
                if (target != null) {
                    try (InputStream in = new java.io.FileInputStream(library);
                         OutputStream out = context.getContentResolver().openOutputStream(target.getUri(), "w")) {
                        if (out != null) transfer(in, out);
                    }
                }
            } else {
                Log.w(TAG, "Touch-controls native library was not packaged; mod data was copied only.");
            }
            DocumentFile activeMods = root.findFile("mods/active_mods.txt");
            if (activeMods == null) activeMods = root.findFile("active_mods.txt");
            if (activeMods == null) activeMods = root.createFile("text/plain", "active_mods.txt");
            if (activeMods != null) {
                try (OutputStream out = context.getContentResolver().openOutputStream(activeMods.getUri(), "wt")) {
                    if (out != null) out.write("ManiaTouchControls\\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
                }
            }
            Log.i(TAG, "Touch-controls mod files copied to the selected game folder.");
        } catch (Exception e) {
            Log.e(TAG, "Could not install touch-controls mod", e);
        }
    }

    private static DocumentFile childDirectory(DocumentFile parent, String name) {
        DocumentFile child = parent.findFile(name);
        if (child == null || !child.isDirectory()) {
            if (child != null) child.delete();
            child = parent.createDirectory(name);
        }
        return child;
    }

    private static void copyAssetTree(Context context, String assetPath, DocumentFile destination) throws Exception {
        String[] children = context.getAssets().list(assetPath);
        if (children == null || children.length == 0) {
            copyAssetFile(context, assetPath, destination.getParentFile(), destination.getName());
            return;
        }
        for (String child : children) {
            String childPath = assetPath + "/" + child;
            String[] nested = context.getAssets().list(childPath);
            if (nested != null && nested.length > 0) {
                copyAssetTree(context, childPath, childDirectory(destination, child));
            } else {
                copyAssetFile(context, childPath, destination, child);
            }
        }
    }

    private static void copyAssetFile(Context context, String assetPath, DocumentFile destination, String name) throws Exception {
        DocumentFile old = destination.findFile(name);
        if (old != null) old.delete();
        DocumentFile target = destination.createFile("application/octet-stream", name);
        if (target == null) return;
        try (InputStream in = context.getAssets().open(assetPath);
             OutputStream out = context.getContentResolver().openOutputStream(target.getUri(), "w")) {
            if (out != null) transfer(in, out);
        }
    }

    private static void transfer(InputStream in, OutputStream out) throws Exception {
        byte[] buffer = new byte[8192];
        int count;
        while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
        out.flush();
    }
}
