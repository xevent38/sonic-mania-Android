package org.rems.rsdkv5;

import android.content.Context;
import android.net.Uri;
import android.util.Log;
import androidx.documentfile.provider.DocumentFile;
import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;

public final class TouchModInstaller {
    private static final String TAG = "SonicManiaMods";
    private TouchModInstaller() {}

    public static void install(Context context, Uri treeUri) {
        if (treeUri == null) return;
        try {
            DocumentFile root = DocumentFile.fromTreeUri(context, treeUri);
            if (root == null) return;
            enableDevMenu(context, root);
            DocumentFile mods = childDirectory(root, "mods");
            removeMod(context, mods, "ManiaTouchControls");
            installMod(context, mods, "UltrawideMania");
            Log.i(TAG, "ManiaTouchControls removed; Ultrawide Mania installed.");
        } catch (Exception e) {
            Log.e(TAG, "Could not install game mods", e);
        }
    }



    // Enable the engine's built-in Retro Engine Dev Menu (including its real Mods screen).
    private static void enableDevMenu(Context context, DocumentFile root) throws Exception {
        DocumentFile config = root.findFile("settings.ini");
        String current = "";
        if (config != null && config.isFile()) {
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
        boolean inGame = false, gameSection = false, hasEntry = false;
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.startsWith("[") && trimmed.endsWith("]")) {
                if (inGame && !hasEntry) {
                    updated.append("devMenu=y\n");
                    hasEntry = true;
                }
                inGame = trimmed.equalsIgnoreCase("[Game]");
                if (inGame) gameSection = true;
            }
            if (inGame && trimmed.toLowerCase(java.util.Locale.ROOT).startsWith("devmenu=")) {
                updated.append("devMenu=y");
                hasEntry = true;
            } else {
                updated.append(line);
            }
            updated.append('\n');
        }
        if (inGame && !hasEntry) updated.append("devMenu=y\n");
        if (!gameSection) updated.append("[Game]\ndevMenu=y\n");

        if (config == null) config = root.createFile("text/plain", "settings.ini");
        if (config != null) {
            try (OutputStream out = context.getContentResolver().openOutputStream(config.getUri(), "wt")) {
                if (out != null) out.write(updated.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }
        }
    }


    private static void removeMod(Context context, DocumentFile mods, String name) throws Exception {
        DocumentFile old = mods.findFile(name);
        if (old != null) deleteTree(old);
        DocumentFile config = mods.findFile("modconfig.ini");
        if (config == null || !config.isFile()) return;
        String current = "";
        try (InputStream in = context.getContentResolver().openInputStream(config.getUri())) {
            if (in != null) {
                java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
                byte[] buffer = new byte[4096];
                int count;
                while ((count = in.read(buffer)) != -1) bytes.write(buffer, 0, count);
                current = bytes.toString("UTF-8");
            }
        }
        StringBuilder updated = new StringBuilder();
        for (String line : current.split("\\r?\\n")) {
            if (!line.trim().toLowerCase(java.util.Locale.ROOT).startsWith(name.toLowerCase(java.util.Locale.ROOT) + "=")) {
                updated.append(line).append('\n');
            }
        }
        try (OutputStream out = context.getContentResolver().openOutputStream(config.getUri(), "wt")) {
            if (out != null) out.write(updated.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
    }

    private static void deleteTree(DocumentFile file) {
        if (file.isDirectory()) {
            for (DocumentFile child : file.listFiles()) deleteTree(child);
        }
        file.delete();
    }

    private static void installMod(Context context, DocumentFile mods, String name) throws Exception {
        DocumentFile mod = childDirectory(mods, name);
        copyAssetTree(context, name, mod);
        File library = new File(context.getApplicationInfo().nativeLibraryDir, "lib" + name + ".so");
        if (library.isFile()) {
            DocumentFile old = mod.findFile(library.getName());
            if (old != null) old.delete();
            DocumentFile target = mod.createFile("application/octet-stream", library.getName());
            if (target != null) {
                try (InputStream in = new java.io.FileInputStream(library);
                     OutputStream out = context.getContentResolver().openOutputStream(target.getUri(), "w")) {
                    if (out != null) transfer(in, out);
                }
            }
        } else {
            throw new IllegalStateException("Missing native mod library: " + library.getName());
        }
        enableMod(context, mods, name);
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
        String[] lines = current.split("\\r?\n");
        StringBuilder updated = new StringBuilder();
        boolean inMods = false, hasSection = false, hasEntry = false;
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.startsWith("[") && trimmed.endsWith("]")) {
                if (inMods && !hasEntry) {
                    updated.append(modName).append("=y\n");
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
            updated.append('\n');
        }
        if (!hasSection) updated.append("[mods]\n");
        if (!hasEntry) updated.append(modName).append("=y\n");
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
            if (nested != null && nested.length > 0) copyAssetTree(context, childPath, childDirectory(destination, child));
            else copyAssetFile(context, childPath, destination, child);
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
