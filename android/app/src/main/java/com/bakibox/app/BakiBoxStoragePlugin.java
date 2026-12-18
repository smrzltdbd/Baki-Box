package com.bakibox.app;

import android.content.ContentResolver;
import android.content.Intent;
import android.content.ClipData;
import android.os.Build;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import android.appwidget.AppWidgetManager;
import android.net.Uri;
import android.provider.DocumentsContract;

import androidx.activity.result.ActivityResult;
import androidx.documentfile.provider.DocumentFile;
import androidx.core.content.FileProvider;

import com.getcapacitor.JSObject;
import com.getcapacitor.annotation.ActivityCallback;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import org.json.JSONArray;
import org.json.JSONObject;

@CapacitorPlugin(name = "BakiBoxStorage")
public class BakiBoxStoragePlugin extends Plugin {
    private static final String PREFS = "bakibox_backup_access";
    private static final String TREE_URI = "tree_uri";
    private static final String FILE_URI = "file_uri";
    private static final String FILE_NAME = "bakibox-recovery.json";

    @PluginMethod
    public void isInternalStorageReady(PluginCall call) {
        call.resolve(resultObject(true));
    }

    @PluginMethod
    public void createBackupFile(PluginCall call) {
        String content = call.getString("content", "{}");
        try { writeInternal(content); } catch (Exception e) { call.reject("Could not write the internal recovery file", e); return; }
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/json");
        intent.putExtra(Intent.EXTRA_TITLE, FILE_NAME);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION |
                Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try { startActivityForResult(call, intent, "backupDocumentResult"); }
        catch (Exception e) { JSObject out = resultObject(true); out.put("persistent", false); call.resolve(out); }
    }

    @ActivityCallback
    private void backupDocumentResult(PluginCall call, ActivityResult result) {
        if (call == null) return;
        if (result.getResultCode() != android.app.Activity.RESULT_OK || result.getData() == null || result.getData().getData() == null) {
            JSObject out = resultObject(true); out.put("persistent", false); call.resolve(out); return;
        }
        Uri uri = result.getData().getData();
        int flags = result.getData().getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        try {
            getContext().getContentResolver().takePersistableUriPermission(uri, flags);
            getContext().getSharedPreferences(PREFS, 0).edit().putString(FILE_URI, uri.toString()).apply();
            writeUri(uri, call.getString("content", "{}"));
            JSObject out = resultObject(true); out.put("persistent", true); call.resolve(out);
        } catch (Exception e) {
            JSObject out = resultObject(true); out.put("persistent", false); call.resolve(out);
        }
    }

    @PluginMethod
    public void findExistingBackup(PluginCall call) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/json");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION |
                Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try { startActivityForResult(call, intent, "existingBackupResult"); }
        catch (Exception e) { call.resolve(resultObject(false)); }
    }

    @ActivityCallback
    private void existingBackupResult(PluginCall call, ActivityResult result) {
        if (call == null) return;
        if (result.getResultCode() != android.app.Activity.RESULT_OK || result.getData() == null || result.getData().getData() == null) {
            call.resolve(resultObject(false)); return;
        }
        Uri uri = result.getData().getData();
        int flags = result.getData().getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        try {
            getContext().getContentResolver().takePersistableUriPermission(uri, flags);
            getContext().getSharedPreferences(PREFS, 0).edit().putString(FILE_URI, uri.toString()).apply();
            JSObject out = resultObject(true); out.put("persistent", true); out.put("content", readUri(uri)); call.resolve(out);
        } catch (Exception e) { call.reject("Could not read the selected BakiBox backup", e); }
    }

    @PluginMethod
    public void exportRecovery(PluginCall call) {
        String content = call.getString("content", "{}");
        try {
            File file = internalRecoveryFile(); writeInternal(content);
            Uri uri = FileProvider.getUriForFile(getContext(), getContext().getPackageName() + ".fileprovider", file);
            Intent send = new Intent(Intent.ACTION_SEND).setType("application/json");
            send.putExtra(Intent.EXTRA_STREAM, uri);
            send.putExtra(Intent.EXTRA_SUBJECT, "BakiBox recovery backup");
            send.setClipData(ClipData.newUri(getContext().getContentResolver(), FILE_NAME, uri));
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            getActivity().startActivity(Intent.createChooser(send, "Share BakiBox backup"));
            call.resolve(resultObject(true));
        } catch (Exception e) { call.reject("Could not share the recovery backup", e); }
    }

    @PluginMethod
    public void chooseBackupFolder(PluginCall call) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Uri documents = DocumentsContract.buildTreeDocumentUri("com.android.externalstorage.documents", "primary:Documents");
            intent.putExtra(DocumentsContract.EXTRA_INITIAL_URI, documents);
        }
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION |
                Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
        startActivityForResult(call, intent, "folderResult");
    }

    @ActivityCallback
    private void folderResult(PluginCall call, ActivityResult result) {
        if (call == null) return;
        if (result.getResultCode() != android.app.Activity.RESULT_OK || result.getData() == null || result.getData().getData() == null) {
            call.resolve(resultObject(false));
            return;
        }
        Uri uri = result.getData().getData();
        int flags = result.getData().getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        try {
            getContext().getContentResolver().takePersistableUriPermission(uri, flags);
            getContext().getSharedPreferences(PREFS, 0).edit().putString(TREE_URI, uri.toString()).apply();
            if (ensureBackupDirectory(uri) == null) throw new IllegalStateException("The selected folder is not writable");
            JSObject out = resultObject(true);
            call.resolve(out);
        } catch (Exception e) {
            call.reject("Could not access the selected folder", e);
        }
    }

    @PluginMethod
    public void hasPersistentBackupAccess(PluginCall call) {
        call.resolve(resultObject(savedFileUri() != null || savedTreeUri() != null));
    }

    @PluginMethod
    public void hasFolderAccess(PluginCall call) {
        Uri uri = savedTreeUri();
        JSObject out = resultObject(uri != null && DocumentFile.fromTreeUri(getContext(), uri) != null);
        call.resolve(out);
    }

    @PluginMethod
    public void writeRecovery(PluginCall call) {
        String content = call.getString("content");
        if (content == null) { call.reject("Recovery content is required"); return; }
        try {
            writeInternal(content);
            boolean persistent = false;
            if (Boolean.TRUE.equals(call.getBoolean("updatePersistent", false))) {
                try { Uri file = recoveryFile(true); if (file != null) { writeUri(file, content); persistent = true; } } catch (Exception ignored) {}
            }
            JSObject out = resultObject(true); out.put("persistent", persistent); call.resolve(out);
        } catch (Exception e) { call.reject("Could not write the internal recovery file", e); }
    }

    @PluginMethod
    public void readRecovery(PluginCall call) {
        try {
            String external = null, internal = null;
            try { Uri uri = recoveryFile(false); if (uri != null) external = readUri(uri); } catch (Exception ignored) {}
            try { File file = internalRecoveryFile(); if (file.exists()) internal = readInternal(); } catch (Exception ignored) {}
            String content = chooseNewestRecovery(external, internal);
            if (content == null) { call.resolve(resultObject(false)); return; }
            JSObject out = resultObject(true); out.put("content", content); out.put("persistent", savedFileUri() != null || savedTreeUri() != null); call.resolve(out);
        } catch (Exception e) { call.reject("Could not read the BakiBox recovery file", e); }
    }

    private String chooseNewestRecovery(String external, String internal) {
        if (external == null || external.isEmpty()) return internal;
        if (internal == null || internal.isEmpty()) return external;
        boolean hasExternalData = recoveryHasRecords(external), hasInternalData = recoveryHasRecords(internal);
        if (hasExternalData != hasInternalData) return hasExternalData ? external : internal;
        return recoveryTimestamp(external) >= recoveryTimestamp(internal) ? external : internal;
    }

    private boolean recoveryHasRecords(String text) {
        try {
            JSONObject envelope = new JSONObject(text);
            JSONObject data = envelope.optJSONObject("data");
            if (data == null) data = envelope;
            JSONObject profiles = data.optJSONObject("profiles");
            if (profiles != null) {
                java.util.Iterator<String> keys = profiles.keys();
                while (keys.hasNext()) if (profileHasRecords(profiles.optJSONObject(keys.next()))) return true;
                return false;
            }
            return profileHasRecords(data);
        } catch (Exception e) { return false; }
    }

    private boolean profileHasRecords(JSONObject profile) {
        if (profile == null) return false;
        JSONArray customers = profile.optJSONArray("customers");
        JSONArray transactions = profile.optJSONArray("transactions");
        JSONArray reminders = profile.optJSONArray("reminders");
        return (customers != null && customers.length() > 0) || (transactions != null && transactions.length() > 0) || (reminders != null && reminders.length() > 0);
    }

    private long recoveryTimestamp(String text) {
        try { return new JSONObject(text).optLong("createdAt", 0); } catch (Exception e) { return 0; }
    }

    @PluginMethod
    public void deleteRecovery(PluginCall call) {
        try {
            Uri direct = savedFileUri();
            Uri file = recoveryFile(false);
            boolean deleted = file != null && DocumentsContract.deleteDocument(getContext().getContentResolver(), file);
            if (direct != null) {
                getContext().getSharedPreferences(PREFS, 0).edit().remove(FILE_URI).apply();
                try { getContext().getContentResolver().releasePersistableUriPermission(direct, Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION); } catch (Exception ignored) {}
            }
            call.resolve(resultObject(deleted));
        } catch (Exception e) { call.reject("Could not delete the BakiBox recovery file", e); }
    }

    @PluginMethod
    public void deleteInternalRecovery(PluginCall call) {
        boolean deleted = internalRecoveryFile().delete();
        call.resolve(resultObject(deleted || !internalRecoveryFile().exists()));
    }

    @PluginMethod
    public void scheduleLocalAlarms(PluginCall call) {
        String scheduleId = call.getString("scheduleId", "bakibox-default");
        JSONArray alarms = call.getArray("alarms");
        try {
            boolean exact = BakiBoxLoanAlarmReceiver.replaceSchedule(getContext(), scheduleId, alarms);
            JSObject out = resultObject(true);
            out.put("exact", exact);
            call.resolve(out);
        } catch (Exception e) { call.reject("Could not schedule BakiBox reminders", e); }
    }

    @PluginMethod
    public void clearFinanceAlarms(PluginCall call) {
        BakiBoxLoanAlarmReceiver.clearAll(getContext());
        call.resolve(resultObject(true));
    }

    @PluginMethod
    public void openCalendarEvent(PluginCall call) {
        try {
            long startAt = call.getData().optLong("startAt", System.currentTimeMillis());
            String title = call.getString("title", "BakiBox loan payment");
            String details = call.getString("details", "BakiBox reminder");
            Intent intent = new Intent(Intent.ACTION_INSERT, android.provider.CalendarContract.Events.CONTENT_URI);
            intent.putExtra(android.provider.CalendarContract.Events.TITLE, title);
            intent.putExtra(android.provider.CalendarContract.Events.DESCRIPTION, details);
            intent.putExtra(android.provider.CalendarContract.EXTRA_EVENT_BEGIN_TIME, startAt);
            intent.putExtra(android.provider.CalendarContract.EXTRA_EVENT_END_TIME, startAt + 60L * 60L * 1000L);
            getActivity().startActivity(intent);
            call.resolve(resultObject(true));
        } catch (Exception e) { call.resolve(resultObject(false)); }
    }

    @PluginMethod
    public void openClockAlarm(PluginCall call) {
        try {
            long startAt = call.getData().optLong("startAt", System.currentTimeMillis());
            java.util.Calendar due = java.util.Calendar.getInstance();
            due.setTimeInMillis(startAt);
            Intent intent = new Intent(android.provider.AlarmClock.ACTION_SET_ALARM);
            intent.putExtra(android.provider.AlarmClock.EXTRA_HOUR, due.get(java.util.Calendar.HOUR_OF_DAY));
            intent.putExtra(android.provider.AlarmClock.EXTRA_MINUTES, due.get(java.util.Calendar.MINUTE));
            intent.putExtra(android.provider.AlarmClock.EXTRA_MESSAGE, call.getString("title", "BakiBox loan payment"));
            intent.putExtra(android.provider.AlarmClock.EXTRA_SKIP_UI, false);
            getActivity().startActivity(intent);
            call.resolve(resultObject(true));
        } catch (Exception e) { call.resolve(resultObject(false)); }
    }

    @PluginMethod
    public void updateWidget(PluginCall call) {
        getContext().getSharedPreferences("bakibox_widget_state", 0).edit()
                .putString("activeProfile", call.getString("activeProfile", "bakiDei"))
                .putString("baki_nei", call.getString("bakiNeiBalance", "৳0"))
                .putString("baki_dei", call.getString("bakiDeiBalance", "৳0"))
                .putString("savings", call.getString("savingsBalance", "৳0"))
                .putString("bakiNeiStatus", call.getString("bakiNeiStatus", "No outstanding baki"))
                .putString("bakiDeiStatus", call.getString("bakiDeiStatus", "Incoming Baki · payments to repay"))
                .putString("savingsStatus", call.getString("savingsStatus", "Savings plan not set"))
                .putString("activeBadge", call.getString("activeBadge", "ACTIVE"))
                .putString("latestTransaction", call.getString("latestTransaction", "Latest transaction · —"))
                .putString("updatedSummary", call.getString("updatedSummary", "Updated just now"))
                .apply();
        BakiBoxWidgetProvider.refresh(getContext());
        call.resolve(resultObject(true));
    }

    private File internalRecoveryFile() { return new File(getContext().getFilesDir(), FILE_NAME); }

    private void writeInternal(String content) throws Exception {
        try (FileOutputStream stream = new FileOutputStream(internalRecoveryFile(), false)) {
            stream.write(content.getBytes(StandardCharsets.UTF_8)); stream.flush();
        }
    }

    private String readInternal() throws Exception {
        try (FileInputStream stream = new FileInputStream(internalRecoveryFile()); ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192]; int count;
            while ((count = stream.read(buffer)) != -1) bytes.write(buffer, 0, count);
            return bytes.toString("UTF-8");
        }
    }

    private void writeUri(Uri uri, String content) throws Exception {
        try (OutputStream stream = getContext().getContentResolver().openOutputStream(uri, "wt")) {
            if (stream == null) throw new IllegalStateException("Unable to open recovery file");
            stream.write(content.getBytes(StandardCharsets.UTF_8)); stream.flush();
        }
    }

    private String readUri(Uri uri) throws Exception {
        try (InputStream stream = getContext().getContentResolver().openInputStream(uri); ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
            if (stream == null) return null;
            byte[] buffer = new byte[8192]; int count;
            while ((count = stream.read(buffer)) != -1) bytes.write(buffer, 0, count);
            return bytes.toString("UTF-8");
        }
    }

    private Uri savedFileUri() {
        String value = getContext().getSharedPreferences(PREFS, 0).getString(FILE_URI, null);
        if (value == null) return null;
        Uri uri = Uri.parse(value);
        for (android.content.UriPermission permission : getContext().getContentResolver().getPersistedUriPermissions()) {
            if (permission.getUri().equals(uri) && permission.isReadPermission() && permission.isWritePermission()) return uri;
        }
        return null;
    }

    private Uri savedTreeUri() {
        String value = getContext().getSharedPreferences(PREFS, 0).getString(TREE_URI, null);
        if (value == null) return null;
        Uri uri = Uri.parse(value);
        for (android.content.UriPermission permission : getContext().getContentResolver().getPersistedUriPermissions()) {
            if (permission.getUri().equals(uri) && permission.isReadPermission() && permission.isWritePermission()) return uri;
        }
        return null;
    }

    private Uri recoveryFile(boolean create) throws Exception {
        Uri direct = savedFileUri();
        if (direct != null) return direct;
        Uri tree = savedTreeUri();
        if (tree == null) return null;
        Uri directory = ensureBackupDirectory(tree);
        if (directory == null) return null;
        DocumentFile folder = DocumentFile.fromTreeUri(getContext(), tree);
        DocumentFile backup = folder;
        if (backup != null && (backup.getName() == null || !backup.getName().equalsIgnoreCase("BakiBox"))) backup = backup.findFile("BakiBox");
        if (backup == null || !backup.isDirectory()) return null;
        DocumentFile file = backup.findFile(FILE_NAME);
        if (file == null && create) file = backup.createFile("application/json", FILE_NAME);
        return file == null ? null : file.getUri();
    }

    private Uri ensureBackupDirectory(Uri tree) throws Exception {
        DocumentFile root = DocumentFile.fromTreeUri(getContext(), tree);
        if (root == null || !root.canWrite()) return null;
        DocumentFile folder = root.findFile("BakiBox");
        if (folder == null && root.getName() != null && root.getName().equalsIgnoreCase("BakiBox")) folder = root;
        if (folder == null) folder = root.createDirectory("BakiBox");
        return folder == null ? null : folder.getUri();
    }

    private JSObject resultObject(boolean ok) {
        JSObject result = new JSObject(); result.put("ok", ok); return result;
    }
}
