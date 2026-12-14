package com.yourname.webhooksender;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final int MATCH = LinearLayout.LayoutParams.MATCH_PARENT;
    private static final int WRAP = LinearLayout.LayoutParams.WRAP_CONTENT;
    private static final int PICK_FILE = 1;

    private final List<String[]> hooks = new ArrayList<>(); // each entry: {name, url}
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private ArrayAdapter<String> adapter;
    private Spinner picker;
    private EditText message;
    private Button attach;
    private Button send;
    private Uri file;
    private String fileName;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        int pad = dp(16);

        picker = new Spinner(this);
        picker.setId(1); // fixed ids let Android restore selection and text on rotation
        adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item);
        picker.setAdapter(adapter);
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(picker, new LinearLayout.LayoutParams(0, WRAP, 1f));
        row.addView(button("Add", v -> showAddDialog()));
        row.addView(button("Delete", v -> confirmDelete()));

        message = new EditText(this);
        message.setId(2);
        message.setHint("Message");
        message.setGravity(Gravity.TOP | Gravity.START);
        message.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        attach = button("", v -> pickOrRemoveFile());
        attach.setAllCaps(false);
        attach.setSingleLine();
        attach.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        send = button("Send", v -> send());

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);
        root.addView(row, new LinearLayout.LayoutParams(MATCH, WRAP));
        root.addView(message, new LinearLayout.LayoutParams(MATCH, 0, 1f));
        root.addView(attach, new LinearLayout.LayoutParams(MATCH, WRAP));
        root.addView(send, new LinearLayout.LayoutParams(MATCH, WRAP));
        if (Build.VERSION.SDK_INT >= 35) { // Android 15+ draws edge-to-edge: keep clear of bars and keyboard
            root.setOnApplyWindowInsetsListener((v, insets) -> {
                Insets i = insets.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                v.setPadding(i.left + pad, i.top + pad, i.right + pad, i.bottom + pad);
                return insets;
            });
        }
        setContentView(root);
        load();
        if (state == null) setFile(null, null);
        else setFile(state.getParcelable("file"), state.getString("fileName"));
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putParcelable("file", file);
        state.putString("fileName", fileName);
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != PICK_FILE || result != RESULT_OK) return;
        setFile(data.getData(), displayName(data.getData()));
    }

    @Override
    protected void onDestroy() {
        io.shutdown();
        super.onDestroy();
    }

    private void showAddDialog() {
        EditText name = new EditText(this);
        name.setHint("Name");
        name.setSingleLine();
        EditText url = new EditText(this);
        url.setHint("https://…");
        url.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        box.addView(name);
        box.addView(url);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Add webhook")
                .setView(box)
                .setPositiveButton("Save", null) // set below so invalid input keeps the dialog open
                .setNegativeButton("Cancel", null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String n = name.getText().toString().trim();
            String u = url.getText().toString().trim();
            if (n.isEmpty()) { name.setError("Required"); return; }
            if (!isHttpsUrl(u)) { url.setError("Must be a full https:// URL"); return; }
            hooks.add(new String[]{n, u});
            save();
            refresh();
            picker.setSelection(hooks.size() - 1);
            dialog.dismiss();
        }));
        dialog.show();
    }

    private void confirmDelete() {
        int i = picker.getSelectedItemPosition();
        if (i < 0 || i >= hooks.size()) { toast("Nothing to delete"); return; }
        new AlertDialog.Builder(this)
                .setMessage("Delete \"" + hooks.get(i)[0] + "\"?")
                .setPositiveButton("Delete", (d, w) -> { hooks.remove(i); save(); refresh(); })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void pickOrRemoveFile() {
        if (file != null) { setFile(null, null); return; }
        startActivityForResult(new Intent(Intent.ACTION_GET_CONTENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("*/*"), PICK_FILE);
    }

    private void setFile(Uri uri, String name) {
        file = uri;
        fileName = name;
        attach.setText(uri == null ? "Attach file" : "Remove " + name);
    }

    private String displayName(Uri uri) {
        String[] columns = {OpenableColumns.DISPLAY_NAME};
        try (Cursor c = getContentResolver().query(uri, columns, null, null, null)) {
            if (c != null && c.moveToFirst() && !c.isNull(0)) return c.getString(0);
        }
        return uri.getLastPathSegment();
    }

    private void setSending(boolean sending) {
        attach.setEnabled(!sending);
        send.setEnabled(!sending);
    }

    private int post(String url, String text, Uri uri, String name) throws Exception {
        // "text" suits Slack/most webhooks, "content" suits Discord; others ignore the extra key.
        String json = new JSONObject().put("text", text).put("content", text).toString();
        if (uri == null) return Webhook.postJson(url, json);
        String type = getContentResolver().getType(uri);
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            return Webhook.postFile(url, json, name, type == null ? "application/octet-stream" : type, in);
        }
    }

    private void send() {
        int i = picker.getSelectedItemPosition();
        String text = message.getText().toString();
        if (i < 0 || i >= hooks.size()) { toast("Add a webhook first"); return; }
        if (text.trim().isEmpty() && file == null) { toast("Nothing to send"); return; }
        String url = hooks.get(i)[1];
        prefs().edit().putInt("selected", i).apply();
        Uri uri = file;
        String name = fileName;
        setSending(true);

        io.execute(() -> {
            String result;
            try {
                int code = post(url, text, uri, name);
                result = code >= 200 && code < 300 ? null : "Failed: HTTP " + code;
            } catch (Exception e) {
                result = "Failed: " + e.getClass().getSimpleName();
            }
            String error = result;
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                setSending(false);
                if (error != null) { toast(error); return; }
                message.setText("");
                setFile(null, null);
                toast("Sent");
            });
        });
    }

    // ---- storage: a JSON array of {name, url} in private SharedPreferences

    private SharedPreferences prefs() {
        return getSharedPreferences("webhooks", MODE_PRIVATE);
    }

    private void load() {
        hooks.clear();
        try {
            JSONArray a = new JSONArray(prefs().getString("list", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                hooks.add(new String[]{o.getString("name"), o.getString("url")});
            }
        } catch (Exception ignored) { /* corrupt data: start empty */ }
        refresh();
        int selected = prefs().getInt("selected", 0);
        if (selected < hooks.size()) picker.setSelection(selected);
    }

    private void save() {
        JSONArray a = new JSONArray();
        try {
            for (String[] h : hooks) a.put(new JSONObject().put("name", h[0]).put("url", h[1]));
        } catch (Exception ignored) { /* put() only throws for non-finite numbers */ }
        prefs().edit().putString("list", a.toString()).apply();
    }

    private void refresh() {
        adapter.clear();
        for (String[] h : hooks) adapter.add(h[0]);
    }

    // ---- helpers

    private static boolean isHttpsUrl(String s) {
        Uri u = Uri.parse(s);
        return "https".equalsIgnoreCase(u.getScheme()) && u.getHost() != null && !u.getHost().isEmpty();
    }

    private Button button(String label, View.OnClickListener onClick) {
        Button b = new Button(this);
        b.setText(label);
        b.setOnClickListener(onClick);
        return b;
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
