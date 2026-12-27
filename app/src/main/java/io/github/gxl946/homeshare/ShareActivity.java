package io.github.gxl946.homeshare;

import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Transparent activity opened from the launcher shortcut; copies the APK and opens the share sheet. */
public final class ShareActivity extends Activity {
    private static final String FILE_PROVIDER_AUTHORITY = "io.github.gxl946.homeshare.fileprovider";

    private static final class Prepared {
        final File file;
        final String mime;

        Prepared(File file, String mime) {
            this.file = file;
            this.mime = mime;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String pkg = readTargetPackage(getIntent());
        if (pkg == null || pkg.isEmpty()) {
            Toast.makeText(this, "没有收到要分享的应用", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        Toast.makeText(this, "正在准备分享文件…", Toast.LENGTH_SHORT).show();
        final String target = pkg;
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    final Prepared prepared = prepare(target);
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            launchChooser(target, prepared);
                        }
                    });
                } catch (Throwable t) {
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            Toast.makeText(ShareActivity.this,
                                    "准备分享文件失败：" + t.getMessage(), Toast.LENGTH_LONG).show();
                            finish();
                        }
                    });
                }
            }
        }, "homeshare-prepare").start();
    }

    private static String readTargetPackage(Intent intent) {
        if (intent == null) return null;
        String pkg = intent.getStringExtra(ShortcutHook.EXTRA_TARGET);
        if (pkg != null && !pkg.isEmpty()) return pkg;
        Uri data = intent.getData();
        if (data != null) {
            try {
                return data.getQueryParameter("pkg");
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private Prepared prepare(String packageName) throws Exception {
        PackageManager pm = getPackageManager();
        ApplicationInfo appInfo = pm.getApplicationInfo(packageName, 0);
        PackageInfo pkgInfo = pm.getPackageInfo(packageName, 0);
        String label = String.valueOf(appInfo.loadLabel(pm));
        String baseName = buildShareFileName(label, pkgInfo);

        File dir = new File(getFilesDir(), "shared_apk");
        if (!dir.exists() && !dir.mkdirs()) {
            throw new IOException("无法创建分享目录");
        }
        File[] old = dir.listFiles();
        if (old != null) {
            for (File f : old) {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
            }
        }

        String[] splits = appInfo.splitSourceDirs;
        if (splits != null && splits.length > 0) {
            File out = new File(dir, baseName + ".apks");
            createApksZip(appInfo, out);
            return new Prepared(out, "application/zip");
        }
        File src = new File(appInfo.sourceDir);
        File out = new File(dir, baseName + ".apk");
        copyFile(src, out);
        return new Prepared(out, "application/vnd.android.package-archive");
    }

    private static String buildShareFileName(String appLabel, PackageInfo pkgInfo) {
        String safeName = appLabel == null ? "" : appLabel.trim().replaceAll("[/\\\\:*?\"<>|]", "_");
        if (safeName.isEmpty()) safeName = pkgInfo.packageName;
        String versionName = pkgInfo.versionName;
        long versionCode = pkgInfo.getLongVersionCode();
        if (versionName != null && !versionName.isEmpty()) {
            return safeName + "_" + versionName + "(" + versionCode + ")";
        }
        return safeName + "_(" + versionCode + ")";
    }

    private static void copyFile(File src, File dst) throws IOException {
        try (InputStream in = new FileInputStream(src);
             OutputStream out = new FileOutputStream(dst)) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
        }
    }

    private static void createApksZip(ApplicationInfo appInfo, File outputFile) throws IOException {
        try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(outputFile))) {
            zos.setMethod(ZipOutputStream.STORED);
            addStoredFile(zos, new File(appInfo.sourceDir), "base.apk");
            if (appInfo.splitSourceDirs != null) {
                for (String path : appInfo.splitSourceDirs) {
                    File split = new File(path);
                    addStoredFile(zos, split, split.getName());
                }
            }
        }
    }

    private static void addStoredFile(ZipOutputStream zos, File file, String entryName) throws IOException {
        ZipEntry entry = new ZipEntry(entryName);
        entry.setMethod(ZipEntry.STORED);
        entry.setSize(file.length());
        entry.setCompressedSize(file.length());
        entry.setCrc(computeCrc32(file));
        zos.putNextEntry(entry);
        try (InputStream in = new FileInputStream(file)) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) {
                zos.write(buf, 0, n);
            }
        }
        zos.closeEntry();
    }

    private static long computeCrc32(File file) throws IOException {
        CRC32 crc = new CRC32();
        try (InputStream in = new FileInputStream(file)) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) {
                crc.update(buf, 0, n);
            }
        }
        return crc.getValue();
    }

    private void launchChooser(String packageName, Prepared prepared) {
        try {
            Uri uri = FileProvider.getUriForFile(this, FILE_PROVIDER_AUTHORITY, prepared.file);
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType(prepared.mime);
            send.putExtra(Intent.EXTRA_STREAM, uri);
            send.putExtra(Intent.EXTRA_SUBJECT, prepared.file.getName());
            send.putExtra("android.intent.extra.PACKAGE_NAME", packageName);
            send.putExtra("com.miui.mishare.extra.MISHARE_APK_PACKAGE_NAME", packageName);
            send.setClipData(ClipData.newUri(getContentResolver(), prepared.file.getName(), uri));
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            Intent chooser = Intent.createChooser(send, "分享安装包");
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(chooser);
        } catch (Throwable t) {
            Toast.makeText(this, "打开分享面板失败：" + t.getMessage(), Toast.LENGTH_LONG).show();
        } finally {
            finish();
        }
    }
}