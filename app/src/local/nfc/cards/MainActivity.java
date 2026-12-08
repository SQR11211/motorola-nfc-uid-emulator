package local.nfc.cards;

import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.nfc.*;
import android.nfc.tech.NfcA;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

public final class MainActivity extends Activity implements NfcAdapter.ReaderCallback {
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final AtomicInteger revision = new AtomicInteger();
    private volatile boolean foreground, destroyed, scanning, wanted, busy;
    private volatile CardProfile selected;
    private String appliedUid;
    private boolean needsRecovery;
    private SharedPreferences prefs;
    private CardStore store;
    private NfcController controller;
    private Spinner picker;
    private TextView status, detail;
    private Button start, stop, scan;
    private List<CardProfile> cards = new ArrayList<>();
    private static final int OPEN_JSON = 10;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("state", MODE_PRIVATE);
        wanted = prefs.getBoolean("wanted", false);
        needsRecovery = prefs.getBoolean("sessionActive", false);
        controller = new NfcController(this);
        try { store = new CardStore(this); } catch (IOException e) { throw new RuntimeException(e); }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        buildUi();
        reload(prefs.getString("selected", ""));
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL); root.setPadding(32, 32, 32, 32);
        scroll.addView(root);
        TextView title = text("NFC 卡片", 26); root.addView(title);
        root.addView(text("目前模式：UID 模擬\n完整 MIFARE Classic 區塊與驗證模擬：尚未支援", 16));
        root.addView(text("保持此畫面開啟。離開時復原 NFC；回到此畫面會恢復你已啟用的卡片。", 14));
        picker = new Spinner(this); root.addView(picker);
        detail = text("", 14); root.addView(detail);
        status = text("選擇或錄入一張卡片", 16); root.addView(status);
        Button importer = button("匯入 JSON（完整保存原檔）", 100, root);
        importer.setOnClickListener(v -> openJson());
        scan = button("感應錄入（僅卡號）", 101, root);
        scan.setOnClickListener(v -> startScan());
        Button manual = button("手動錄入 UID", 102, root);
        manual.setOnClickListener(v -> manualInput());
        start = button("啟用所選卡片", 103, root);
        start.setOnClickListener(v -> {
            if (selected == null) { showStatus("請先錄入或選擇卡片"); return; }
            wanted = true; scanning = false; disableReader();
            prefs.edit().putBoolean("wanted", true).apply(); reconcile();
        });
        stop = button("停止模擬並復原 NFC", 104, root);
        stop.setOnClickListener(v -> {
            wanted = false; scanning = false; disableReader();
            prefs.edit().putBoolean("wanted", false).apply(); reconcile();
        });
        Button delete = button("刪除所選卡片", 105, root);
        delete.setOnClickListener(v -> {
            CardProfile card = selected;
            if (card == null) return;
            new AlertDialog.Builder(this).setMessage("刪除「" + card.name + "」？")
                .setNegativeButton("取消", null).setPositiveButton("刪除", (dialog, which) -> {
                    wanted = false; prefs.edit().putBoolean("wanted", false).apply();
                    store.remove(card); reload(""); reconcile();
                }).show();
        });
        picker.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onNothingSelected(AdapterView<?> parent) {}
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                selected = cards.isEmpty() ? null : cards.get(position);
                prefs.edit().putString("selected", selected == null ? "" : selected.fileName).apply();
                describeCard();
                if (foreground && !scanning) reconcile();
            }
        });
        setContentView(scroll);
    }

    private TextView text(String value, int size) {
        TextView v = new TextView(this); v.setText(value); v.setTextSize(size); v.setPadding(0, 12, 0, 12);
        return v;
    }
    private Button button(String label, int id, LinearLayout root) {
        Button v = new Button(this); v.setText(label); v.setId(id);
        root.addView(v, new LinearLayout.LayoutParams(-1, -2)); return v;
    }
    private void showStatus(String value) {
        if (!destroyed) status.setText(value);
    }
    private void describeCard() {
        if (selected == null) { detail.setText("尚未保存卡片"); return; }
        CardProfile c = selected;
        String bytes = c.blockCount == 0 ? "只有識別資料，未讀取扇區" : c.blockCount + " blocks / " + c.dataBytes + " bytes 已保存";
        detail.setText(c.name + "\nUID " + c.uidHex + "\n" + bytes + "\nSHA-256 " + c.sha256.substring(0, 16)
                + "\n啟用時只套用 UID，保留手機原 ATQA / SAK；不會把上述區塊資料寫入 NFC 晶片。");
    }
    private void reload(String preferred) {
        cards = store.load();
        List<String> labels = new ArrayList<>();
        for (CardProfile card : cards) labels.add(card.label());
        if (labels.isEmpty()) labels.add("尚未錄入卡片");
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, labels);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        picker.setAdapter(adapter);
        int index = 0;
        for (int i = 0; i < cards.size(); i++) if (cards.get(i).fileName.equals(preferred)) index = i;
        selected = cards.isEmpty() ? null : cards.get(index);
        picker.setSelection(index);
        describeCard();
    }

    @Override public void onResume() {
        super.onResume(); foreground = true;
        reconcile();
    }
    @Override public void onPause() {
        foreground = false;
        if (scanning) { scanning = false; disableReader(); }
        reconcile();
        super.onPause();
    }
    @Override public void onDestroy() {
        destroyed = true; worker.shutdown(); super.onDestroy();
    }

    private void reconcile() {
        if (controller == null || destroyed) return;
        final int token = revision.incrementAndGet();
        final CardProfile card = selected;
        final boolean enable = foreground && wanted && !scanning && card != null;
        if (enable && !controller.permitted()) {
            busy = false; updateButtons();
            showStatus("需要一次性 ADB 授權：\nadb shell pm grant local.nfc.cards android.permission.WRITE_SECURE_SETTINGS");
            return;
        }
        busy = true; updateButtons();
        worker.execute(() -> {
            if (token != revision.get()) return;
            String message;
            boolean restored = false;
            try {
                if (needsRecovery) {
                    controller.restore();
                    needsRecovery = false; appliedUid = null;
                    prefs.edit().putBoolean("sessionActive", false).commit();
                }
                if (enable) {
                    if (!card.uidHex.equals(appliedUid)) {
                        // Persist before the hardware call so an interrupted process can recover.
                        prefs.edit().putBoolean("sessionActive", true).commit();
                        needsRecovery = true;
                        controller.applyUid(card.uid);
                        appliedUid = card.uidHex; needsRecovery = false;
                    }
                    message = "UID 模擬中：" + card.uidHex + "\n請保持本畫面開啟後靠近讀卡機。";
                } else {
                    if (appliedUid != null || prefs.getBoolean("sessionActive", false)) {
                        controller.restore(); appliedUid = null; needsRecovery = false; restored = true;
                        prefs.edit().putBoolean("sessionActive", false).commit();
                    }
                    message = scanning ? "請將卡片靠近手機背部" : restored ? "模擬已停止，NFC 已復原" : "模擬未啟用";
                }
            } catch (Throwable error) {
                message = "操作失敗：" + readable(error);
                android.util.Log.e("NFCCards", "NFC operation failed", error);
            }
            final String finalMessage = message;
            ui.post(() -> {
                if (destroyed || token != revision.get()) return;
                busy = false; updateButtons(); showStatus(finalMessage);
            });
        });
    }
    private void updateButtons() {
        if (destroyed) return;
        start.setEnabled(!busy && selected != null);
        stop.setEnabled(!busy);
        scan.setEnabled(!busy && !scanning);
    }
    private static String readable(Throwable t) {
        if (t instanceof java.lang.reflect.InvocationTargetException && t.getCause() != null) t = t.getCause();
        return t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage();
    }

    private void openJson() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.setType("*/*"); intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.putExtra("android.provider.extra.INITIAL_URI", Uri.parse("content://com.android.externalstorage.documents/document/primary%3ADownload"));
        startActivityForResult(intent, OPEN_JSON);
    }
    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != OPEN_JSON || result != RESULT_OK || data == null || data.getData() == null) return;
        final Uri uri = data.getData();
        showStatus("正在匯入並檢查 JSON…");
        worker.execute(() -> {
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                if (in == null) throw new IOException("無法開啟檔案");
                CardProfile card = store.save(CardStore.readLimited(in));
                ui.post(() -> {
                    if (destroyed) return;
                    reload(card.fileName);
                    showStatus("已完整保存原檔：" + card.blockCount + " blocks / " + card.dataBytes + " bytes\n目前只支援 UID 模式。");
                    reconcile();
                });
            } catch (Exception error) {
                ui.post(() -> showStatus("匯入失敗：" + readable(error)));
            }
        });
    }

    private void manualInput() {
        LinearLayout fields = new LinearLayout(this); fields.setOrientation(LinearLayout.VERTICAL);
        EditText name = new EditText(this); name.setHint("名稱"); fields.addView(name);
        EditText uid = new EditText(this); uid.setHint("例如 DE AD BE EF"); fields.addView(uid);
        new AlertDialog.Builder(this).setTitle("手動錄入 UID").setView(fields)
            .setNegativeButton("取消", null)
            .setPositiveButton("保存", (dialog, which) -> {
                try {
                    byte[] value = CardProfile.parseUid(uid.getText().toString());
                    CardProfile card = CardProfile.uidOnly(name.getText().toString(), value, 0x20, new byte[]{0, 4});
                    card = store.save(card.original);
                    reload(card.fileName); reconcile();
                } catch (Exception error) { showStatus(readable(error)); }
            }).show();
    }
    private void disableReader() {
        try { if (controller.adapter() != null) controller.adapter().disableReaderMode(this); }
        catch (Exception error) { android.util.Log.w("NFCCards", "Cannot disable reader mode", error); }
    }
    private void startScan() {
        if (controller.adapter() == null || !controller.adapter().isEnabled()) { showStatus("請先開啟 NFC"); return; }
        scanning = true; reconcile();
        final int token = revision.get();
        worker.execute(() -> ui.post(() -> {
            if (!foreground || destroyed || !scanning || revision.get() != token) return;
            try {
                controller.adapter().enableReaderMode(this, this,
                    NfcAdapter.FLAG_READER_NFC_A | NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK | NfcAdapter.FLAG_READER_NO_PLATFORM_SOUNDS, null);
                showStatus("請將卡片靠近手機背部。\n此模式只錄入 UID，不讀取 Classic 扇區。");
            } catch (Exception error) { scanning = false; showStatus(readable(error)); updateButtons(); }
        }));
    }
    @Override public void onTagDiscovered(Tag tag) {
        if (!foreground || !scanning) return;
        try {
            NfcA a = NfcA.get(tag);
            byte[] uid = tag.getId().clone();
            CardProfile card = CardProfile.uidOnly("卡片 " + CardProfile.hex(uid), uid,
                    a == null ? 0x20 : a.getSak(), a == null ? new byte[]{0,4} : a.getAtqa());
            CardProfile saved = store.save(card.original);
            ui.post(() -> {
                if (destroyed) return;
                scanning = false; disableReader(); reload(saved.fileName);
                showStatus("已錄入 UID：" + saved.uidHex); reconcile();
            });
        } catch (Exception error) { ui.post(() -> showStatus("錄入失敗：" + readable(error))); }
    }
}
