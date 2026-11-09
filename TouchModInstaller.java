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

            DocumentFile mods = childDirectory(root, "mods");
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
            enableMod(context, mods, "ManiaTouchControls");
            Log.i(TAG, "Touch-controls mod files copied to the selected game folder.");
        } catch (Exception e) {
            Log.e(TAG, "Could not install touch-controls mod", e);
        }
    }

    private static void enableMod(Context context, DocumentFile mods, String modName) throws Exception {
        DocumentFile config = mods.findFile("modconfig.ini");
        String current = "";
        if (config != null) {
            try (InputStream in = context.getContentResolver().openInputStream(config.getUri())) {
                if (in != null) {
                    java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
                    byte[] buffer = new byte[4096];
                    int count;
                    while ((count = in.read(buffer)) != -1) bytes.write(buffer, 0, count);
                    current = bytes.toString("UTF-8");
                }
            }
        }
        String[] lines = current.split("\\r?\\n");
        StringBuilder updated = new StringBuilder();
        boolean inMods = false, hasSection = false, hasEntry = false;
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.startsWith("[") && trimmed.endsWith("]")) {
                if (inMods && !hasEntry) {
                    updated.append(modName).append("=y\\n");
                    hasEntry = true;
                }
                inMods = trimmed.equalsIgnoreCase("[mods]");
                if (inMods) hasSection = true;
            }
            if (inMods && trimmed.toLowerCase(java.util.Locale.ROOT).startsWith(modName.toLowerCase(java.util.Locale.ROOT) + "=")) {
                updated.append(modName).append("=y");
                hasEntry = true;
            } else {
                updated.append(line);
            }
            updated.append('\\n');
        }
        if (!hasSection) updated.append("[mods]\\n");
        if (!hasEntry) updated.append(modName).append("=y\\n");
        if (config == null) config = mods.createFile("text/plain", "modconfig.ini");
        if (config != null) {
            try (OutputStream out = context.getContentResolver().openOutputStream(config.getUri(), "wt")) {
                if (out != null) out.write(updated.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }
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
