package cn.tgu.schedule.Yxin;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.widget.Toast;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * 网页 <input type="file"> 的桥：拍照 / 相册 / 文件。
 *
 * 学校作业页里的「上传图片」原来点了没反应——因为 WebView 没有接管 onShowFileChooser。
 * 这里给每个 Activity 挂一个实例，弹出「拍照 / 相册 / 文件」三选一，选完把结果回传给网页。
 */
final class FileChooser {

    private final Activity activity;
    private final int requestCode;
    private ValueCallback<Uri[]> callback;
    private Uri cameraUri;

    FileChooser(Activity activity, int requestCode) {
        this.activity = activity;
        this.requestCode = requestCode;
    }

    boolean isWaiting() {
        return callback != null;
    }

    /** 由 WebChromeClient.onShowFileChooser 调用 */
    boolean show(WebChromeClient.FileChooserParams params, ValueCallback<Uri[]> cb) {
        if (callback != null) {
            callback.onReceiveValue(null);
        }
        callback = cb;

        final String[] items = {"拍照", "从相册选择", "选择文件"};
        new AlertDialog.Builder(activity)
                .setTitle("上传图片")
                .setItems(items, new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        if (which == 0) takePhoto();
                        else if (which == 1) pickImage(params);
                        else pickFile(params);
                    }
                })
                .setOnCancelListener(new android.content.DialogInterface.OnCancelListener() {
                    @Override
                    public void onCancel(android.content.DialogInterface dialog) {
                        cancel();
                    }
                })
                .show();
        return true;
    }

    private void takePhoto() {
        try {
            // 用 MediaStore 先占一行，拿到 content:// 才能安全地交给相机（file:// 在 7.0+ 会被拒）
            String name = "shot-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.CHINA)
                    .format(new Date()) + ".jpg";
            android.content.ContentValues cv = new android.content.ContentValues();
            cv.put(MediaStore.Images.Media.DISPLAY_NAME, name);
            cv.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
            if (Build.VERSION.SDK_INT >= 29) {
                cv.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Tgu");
            }
            cameraUri = activity.getContentResolver()
                    .insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
            if (cameraUri == null) {
                Toast.makeText(activity, "无法创建照片文件", Toast.LENGTH_SHORT).show();
                cancel();
                return;
            }
            Intent intent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            intent.putExtra(MediaStore.EXTRA_OUTPUT, cameraUri);
            intent.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            if (intent.resolveActivity(activity.getPackageManager()) == null) {
                Toast.makeText(activity, "这台设备没有相机应用", Toast.LENGTH_SHORT).show();
                cancel();
                return;
            }
            activity.startActivityForResult(intent, requestCode);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(activity, "打不开相机：" + e.getMessage(), Toast.LENGTH_SHORT).show();
            cancel();
        } catch (Throwable t) {
            Toast.makeText(activity, "拍照失败：" + t, Toast.LENGTH_SHORT).show();
            cancel();
        }
    }

    private void pickImage(WebChromeClient.FileChooserParams params) {
        try {
            Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("image/*");
            start(intent, params);
        } catch (Throwable t) {
            pickFile(params);
        }
    }

    private void pickFile(WebChromeClient.FileChooserParams params) {
        try {
            Intent intent = params != null ? params.createIntent() : null;
            if (intent == null) {
                intent = new Intent(Intent.ACTION_GET_CONTENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("*/*");
            }
            start(intent, params);
        } catch (Throwable t) {
            Toast.makeText(activity, "打不开文件选择器：" + t, Toast.LENGTH_SHORT).show();
            cancel();
        }
    }

    private void start(Intent intent, WebChromeClient.FileChooserParams params) {
        boolean multiple = params != null && params.getMode() == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE;
        if (multiple) intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        try {
            activity.startActivityForResult(Intent.createChooser(intent, "选择文件"), requestCode);
        } catch (Throwable t) {
            Toast.makeText(activity, "没有可用的选择器", Toast.LENGTH_SHORT).show();
            cancel();
        }
    }

    /** 由 Activity.onActivityResult 转发 */
    boolean onResult(int reqCode, int resultCode, Intent data) {
        if (reqCode != requestCode) return false;
        if (callback == null) return true;
        Uri[] result = null;
        if (resultCode == Activity.RESULT_OK) {
            List<Uri> list = new ArrayList<>();
            if (data == null || (data.getData() == null && data.getClipData() == null)) {
                if (cameraUri != null) list.add(cameraUri);
            } else if (data.getClipData() != null) {
                for (int i = 0; i < data.getClipData().getItemCount(); i++) {
                    list.add(data.getClipData().getItemAt(i).getUri());
                }
            } else if (data.getData() != null) {
                list.add(data.getData());
            }
            if (!list.isEmpty()) result = list.toArray(new Uri[0]);
        }
        callback.onReceiveValue(result);
        callback = null;
        cameraUri = null;
        return true;
    }

    void cancel() {
        if (callback != null) {
            callback.onReceiveValue(null);
            callback = null;
        }
        cameraUri = null;
    }
}
