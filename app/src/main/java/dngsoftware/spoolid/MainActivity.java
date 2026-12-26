package dngsoftware.spoolid;

import static java.lang.String.format;
import static dngsoftware.spoolid.Utils.*;
import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.nfc.NfcAdapter;
import android.nfc.Tag;
import android.nfc.tech.MifareClassic;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputFilter;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.Log;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.documentfile.provider.DocumentFile;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.flexbox.FlexboxLayout;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.chip.Chip;
import com.google.android.material.datepicker.MaterialDatePicker;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.textfield.TextInputEditText;
import dngsoftware.spoolid.databinding.ActivityMainBinding;
import dngsoftware.spoolid.databinding.AddDialogBinding;
import dngsoftware.spoolid.databinding.ChipBrandBinding;
import dngsoftware.spoolid.databinding.EditDialogBinding;
import dngsoftware.spoolid.databinding.FilamentDialogBinding;
import dngsoftware.spoolid.databinding.ItemLineBinding;
import dngsoftware.spoolid.databinding.ManageDialogBinding;
import dngsoftware.spoolid.databinding.ManualDialogBinding;
import dngsoftware.spoolid.databinding.PickerDialogBinding;
import dngsoftware.spoolid.databinding.SaveDialogBinding;
import dngsoftware.spoolid.databinding.SettingsDialogBinding;
import dngsoftware.spoolid.databinding.SpoolDialogBinding;
import dngsoftware.spoolid.databinding.SpoolPickerDialogBinding;
import dngsoftware.spoolid.databinding.TagDialogBinding;
import dngsoftware.spoolid.databinding.TagSheetBinding;
import dngsoftware.spoolid.databinding.UpdateDialogBinding;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.TimeZone;
import java.util.TreeSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import org.json.JSONArray;
import org.json.JSONObject;

public class MainActivity extends AppCompatActivity implements NfcAdapter.ReaderCallback {

    private static final String TAG = "SpoolID_MainActivity";
    private static final int ACTION_EXPORT = 1;
    private static final int ACTION_IMPORT = 2;
    private static final int PERMISSION_REQUEST_CODE = 2;

    /** What a tag held against the phone is used for right now. */
    private enum TagJob { NONE, READ, WRITE, ERASE }

    interface FailListener { void onFail(@StringRes int message); }

    private MatDB matDb;
    private filamentDB rdb;
    jsonItem[] jsonItems;
    List<String> printerDb;
    int tagWriteCount = 0;
    private NfcAdapter nfcAdapter;
    Tag currentTag = null;
    String MaterialName, MaterialID, MaterialWeight, MaterialColor, PrinterType, MaterialVendor, SelectedPrinter;
    Dialog pickerDialog, customDialog, saveDialog, updateDialog, editDialog, addDialog, tagDialog, printerDialog, settingsDialog, spoolDialog, spoolPickerDialog, filamentDialog;
    tagAdapter tagAdapter;
    RecyclerView tagView;
    private Toast currentToast;
    long jsonVersion;
    boolean encrypted = false;
    byte[] encKey;
    private ActivityMainBinding main;
    private ManualDialogBinding manual;
    private Context context;
    private Activity activity;
    private ExecutorService executorService;
    private Handler mainHandler;
    private ActivityResultLauncher<Intent> exportDirectoryChooser;
    private ActivityResultLauncher<Intent> importFileChooser;
    private ActivityResultLauncher<String> requestPermissionLauncher;
    private ActivityResultLauncher<Void> cameraLauncher;
    private int pendingAction = -1;
    private PickerDialogBinding colorDialog;
    private int pickedColor;

    private BottomSheetDialog tagSheet;
    private TagSheetBinding sheet;
    private TagJob job = TagJob.NONE;
    private boolean tagBusy;
    private String firstTagId;
    private String writeNote;
    private final int[] weightButtons = {R.id.w0, R.id.w1, R.id.w2, R.id.w3, R.id.w4};

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        context = this;
        activity = this;
        setThemeMode(GetSetting(context, "theme", GetSetting(context, "enabledm", false) ? 2 : 0));
        super.onCreate(savedInstanceState);

        main = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(main.getRoot());
        Ui.edgeToEdge(getWindow(), main.getRoot());

        executorService = Executors.newSingleThreadExecutor();
        mainHandler = new Handler(Looper.getMainLooper());
        setupActivityResultLaunchers();

        PrinterManager manager = new PrinterManager(context);
        printerDb = manager.getList();
        PrinterType = GetSetting(context, "printer", "");
        SaveSetting(context, "sm_spool_id", "");

        if (PrinterType.isEmpty()) {
            SaveSetting(context, "newformat", true);
        } else if (printerDb.isEmpty() && !GetSetting(context, "newformat", false)) {
            printerDb.add("K2");
            printerDb.add("K1");
            printerDb.add("HI");
            manager.saveList(printerDb);
            SaveSetting(context, "newformat", true);
        }

        MaterialColor = GetSetting(context, "last_color", "FA7C0C");
        MaterialWeight = GetSetting(context, "last_size", materialWeights[0]);

        main.printerButton.setOnClickListener(v -> choosePrinter());
        main.settingsButton.setOnClickListener(v -> openSettings());
        main.filamentRow.setOnClickListener(v -> openFilaments());
        main.colorRow.setOnClickListener(v -> openPicker(Ui.parseColor(MaterialColor, Color.WHITE), this::setFilamentColor));
        main.spool.setOnClickListener(v -> main.colorRow.performClick());
        main.weights.addOnButtonCheckedListener((group, id, checked) -> {
            if (!checked) return;
            for (int i = 0; i < weightButtons.length; i++) if (weightButtons[i] == id) MaterialWeight = materialWeights[i];
            SaveSetting(context, "last_size", MaterialWeight);
            showSpool();
        });
        main.readbutton.setOnClickListener(v -> openTagSheet(TagJob.READ));
        main.writebutton.setOnClickListener(v -> {
            if (MaterialID == null) {
                openManage();
            } else if (GetSetting(context, "enablesm", false)) {
                openSpoolPicker();
            } else {
                startWriting(null);
            }
        });
        main.noticeAction.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_NFC_SETTINGS)));

        if (printerDb.isEmpty()) {
            showSelection();
            openManage();
        } else {
            String chosen = printerDb.get(0);
            for (String p : printerDb) if (p.equalsIgnoreCase(PrinterType)) chosen = p;
            selectPrinter(chosen);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        try {
            nfcAdapter = NfcAdapter.getDefaultAdapter(context);
            if (nfcAdapter != null && nfcAdapter.isEnabled()) {
                Bundle options = new Bundle();
                options.putInt(NfcAdapter.EXTRA_READER_PRESENCE_CHECK_DELAY, 250);
                nfcAdapter.enableReaderMode(activity, this, NfcAdapter.FLAG_READER_NFC_A, options);
            }
        } catch (Exception ignored) {
        }
        showNotice();
    }

    @Override
    protected void onPause() {
        super.onPause();
        try {
            if (nfcAdapter != null) {
                nfcAdapter.disableReaderMode(this);
            }
        } catch (Exception ignored) {
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executorService.shutdownNow();
        Dialog[] open = {tagSheet, pickerDialog, customDialog, saveDialog, updateDialog, editDialog, addDialog, tagDialog,
                printerDialog, settingsDialog, spoolDialog, spoolPickerDialog, filamentDialog};
        for (Dialog d : open) if (d != null && d.isShowing()) d.dismiss();
    }

    // ---------------------------------------------------------------- main screen

    /** Tells the user what stands in the way of writing tags, before they buy any. */
    private void showNotice() {
        int text = 0;
        boolean off = nfcAdapter != null && !nfcAdapter.isEnabled();
        if (nfcAdapter == null) text = R.string.nfc_none;
        else if (GetSetting(context, "mifare_failed", false)) text = R.string.nfc_failed;
        else if (off) text = R.string.nfc_off;
        else if (!mifareListed() && !GetSetting(context, "mifare_works", false)) text = R.string.nfc_maybe;
        main.notice.setVisibility(text == 0 ? View.GONE : View.VISIBLE);
        main.noticeAction.setVisibility(text == R.string.nfc_off ? View.VISIBLE : View.GONE);
        if (text != 0) main.noticeText.setText(text);
    }

    /** Phones whose NFC chip handles MIFARE Classic report this feature. */
    private boolean mifareListed() {
        return getPackageManager().hasSystemFeature("com.nxp.mifare");
    }

    private void showSelection() {
        main.printerButton.setText(SelectedPrinter == null ? getString(R.string.choose_printer) : SelectedPrinter);
        main.filamentValue.setText(MaterialName == null ? getString(R.string.none_yet) : MaterialName);
        int color = Ui.parseColor(MaterialColor, Color.GRAY);
        main.swatch.setBackground(Ui.swatch(context, color, 14));
        main.colorValue.setText(Ui.colorName(color));
        for (int i = 0; i < materialWeights.length; i++) {
            if (materialWeights[i].equals(MaterialWeight)) main.weights.check(weightButtons[i]);
        }
        showSpool();
        showRecent();
    }

    private void showSpool() {
        main.spool.setFilament(Ui.parseColor(MaterialColor, Color.GRAY), GetMaterialIntWeight(MaterialWeight));
        main.spool.setContentDescription(describe(MaterialName, MaterialColor, MaterialWeight));
    }

    private String describe(String name, String color, String size) {
        return name + ", " + Ui.colorName(Ui.parseColor(color, Color.GRAY)).toLowerCase(Locale.ROOT) + ", " + Ui.size(size);
    }

    private void showRecent() {
        List<RecentSpools.Entry> entries = RecentSpools.list(context, PrinterType);
        main.recentHeading.setVisibility(entries.isEmpty() ? View.GONE : View.VISIBLE);
        main.recent.removeAllViews();
        for (RecentSpools.Entry e : entries) {
            ItemLineBinding line = ItemLineBinding.inflate(getLayoutInflater(), main.recent, true);
            int color = Ui.parseColor(e.color, Color.GRAY);
            line.dot.setBackground(Ui.swatch(context, color, 14));
            line.title.setText(e.name);
            line.sub.setText(getString(R.string.color_and_size, Ui.colorName(color), Ui.size(e.size)));
            line.getRoot().setOnClickListener(v -> {
                MaterialID = e.materialId;
                MaterialWeight = e.size;
                setFilamentColor(e.color);
                loadFilament();
            });
        }
    }

    private void setFilamentColor(String hex) {
        MaterialColor = hex;
        SaveSetting(context, "last_color", hex);
        showSelection();
    }

    private void choosePrinter() {
        if (printerDb.isEmpty()) {
            openManage();
            return;
        }
        PopupMenu menu = new PopupMenu(context, main.printerButton);
        for (String p : printerDb) menu.getMenu().add(p);
        MenuItem manage = menu.getMenu().add(R.string.add_or_remove);
        menu.setOnMenuItemClickListener(item -> {
            if (item == manage) openManage();
            else selectPrinter(String.valueOf(item.getTitle()));
            return true;
        });
        menu.show();
    }

    private void selectPrinter(String name) {
        SelectedPrinter = name;
        PrinterType = name.toLowerCase();
        SaveSetting(context, "printer", PrinterType);
        MaterialID = GetSetting(context, "last_material_" + PrinterType, "");
        setMatDb(PrinterType);
    }

    void setMatDb(String pType) {
        try {
            if (rdb != null && rdb.isOpen()) {
                rdb.close();
            }
            rdb = filamentDB.getInstance(context, pType);
            matDb = rdb.matDB();
        } catch (Exception e) {
            Log.e(TAG, "Could not open the filament list", e);
        }
        loadFilament();
    }

    /** Looks up MaterialID in the current list, or falls back to a sensible first choice. */
    private void loadFilament() {
        Filament f = MaterialID == null ? null : matDb.getFilamentById(MaterialID);
        if (f == null) f = matDb.getFilamentByName("Generic PLA");
        if (f == null) {
            List<Filament> all = matDb.getAllItems();
            if (!all.isEmpty()) f = all.get(0);
        }
        MaterialID = f == null ? null : f.filamentID;
        MaterialName = f == null ? null : f.filamentName;
        MaterialVendor = f == null ? null : f.filamentVendor;
        if (f != null) SaveSetting(context, "last_material_" + PrinterType, MaterialID);
        showSelection();
    }

    // ---------------------------------------------------------------- filament list

    private void openFilaments() {
        if (MaterialID == null) {
            openManage();
            return;
        }
        filamentDialog = new Dialog(context, R.style.Theme_SpoolID);
        FilamentDialogBinding fdl = FilamentDialogBinding.inflate(getLayoutInflater());
        Ui.fullScreen(filamentDialog, fdl.getRoot(), getString(R.string.choose_filament));
        List<Filament> all = matDb.getAllItems();
        LineAdapter<Filament> adapter = new LineAdapter<>((line, f) -> {
            line.title.setText(f.filamentName);
            line.sub.setText(f.filamentVendor);
            line.check.setVisibility(f.filamentID.equals(MaterialID) ? View.VISIBLE : View.GONE);
            line.more.setVisibility(View.VISIBLE);
            line.more.setOnClickListener(v -> filamentMenu(v, f));
            line.getRoot().setOnClickListener(v -> {
                MaterialID = f.filamentID;
                loadFilament();
                filamentDialog.dismiss();
            });
        });
        fdl.list.setLayoutManager(new LinearLayoutManager(context));
        fdl.list.setAdapter(adapter);

        String[] brand = {null};
        Runnable refresh = () -> {
            String query = fdl.search.getText().toString().trim().toLowerCase();
            List<Filament> found = new ArrayList<>();
            for (Filament f : all) {
                boolean brandFits = brand[0] == null || brand[0].equals(f.filamentVendor);
                if (brandFits && (f.filamentVendor + " " + f.filamentName).toLowerCase().contains(query)) found.add(f);
            }
            adapter.show(found);
            fdl.empty.setVisibility(found.isEmpty() ? View.VISIBLE : View.GONE);
        };
        TreeSet<String> brands = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (Filament f : all) brands.add(f.filamentVendor);
        List<String> chips = new ArrayList<>(brands);
        chips.add(0, null);
        for (String name : chips) {
            Chip chip = ChipBrandBinding.inflate(getLayoutInflater(), fdl.brands, false).getRoot();
            chip.setId(View.generateViewId());
            chip.setText(name == null ? getString(R.string.all) : name);
            fdl.brands.addView(chip);
            chip.setOnCheckedChangeListener((v, checked) -> {
                if (!checked) return;
                brand[0] = name;
                refresh.run();
            });
            if (name == null) chip.setChecked(true);
        }
        fdl.search.addTextChangedListener(new AfterText(t -> refresh.run()));
        refresh.run();
        filamentDialog.show();
    }

    private void filamentMenu(View anchor, Filament f) {
        PopupMenu menu = new PopupMenu(context, anchor);
        MenuItem edit = menu.getMenu().add(R.string.edit_filament);
        MenuItem copy = menu.getMenu().add(R.string.copy_filament);
        menu.getMenu().add(R.string.delete_filament);
        menu.setOnMenuItemClickListener(item -> {
            if (item == edit) loadEdit(f.filamentID, f.filamentName);
            else if (item == copy) loadAdd(f.filamentID);
            else Ui.confirm(context, getString(R.string.delete_filament_q, f.filamentName),
                        getString(R.string.delete_filament_msg), R.string.delete_filament, () -> {
                    removeFilament(matDb, f.filamentID);
                    loadFilament();
                    filamentDialog.dismiss();
                    openFilaments();
                });
            return true;
        });
        menu.show();
    }

    // ---------------------------------------------------------------- colour

    interface ColorListener { void onColor(String hex); }

    private void openPicker(int start, ColorListener onPicked) {
        pickerDialog = new Dialog(context, R.style.Theme_SpoolID);
        PickerDialogBinding dl = PickerDialogBinding.inflate(getLayoutInflater());
        colorDialog = dl;
        Ui.fullScreen(pickerDialog, dl.getRoot(), getString(R.string.pick_color));

        int size = Ui.dp(context, 48), gap = Ui.dp(context, 4);
        for (int color : presetColors()) {
            View dot = new View(context);
            FlexboxLayout.LayoutParams params = new FlexboxLayout.LayoutParams(size, size);
            params.setMargins(gap, gap, gap, gap);
            dot.setLayoutParams(params);
            dot.setBackground(Ui.swatch(context, color, 24));
            dot.setContentDescription(Ui.colorName(color));
            dot.setOnClickListener(v -> pickColor(color, null));
            dl.presets.addView(dot);
        }
        dl.field.setListener(color -> pickColor(color, dl.field));
        dl.hex.setFilters(new InputFilter[]{new Utils.HexInputFilter(), new InputFilter.LengthFilter(6), new InputFilter.AllCaps()});
        dl.hex.addTextChangedListener(new AfterText(text -> {
            boolean whole = isValidHexCode(text);
            dl.btncls.setEnabled(whole);
            if (whole && dl.hex.hasFocus()) pickColor(Color.parseColor("#" + text), dl.hex);
        }));
        dl.takePhoto.setOnClickListener(v -> checkPermissionsAndCapture());
        dl.btncls.setOnClickListener(v -> {
            onPicked.onColor(format("%06X", 0xFFFFFF & pickedColor));
            pickerDialog.dismiss();
        });
        pickColor(start, null);
        pickerDialog.show();
    }

    /** Shows the colour everywhere except in the control it came from. */
    private void pickColor(int color, View source) {
        pickedColor = 0xFF000000 | color;
        colorDialog.preview.setBackground(Ui.swatch(context, pickedColor, 14));
        colorDialog.colorName.setText(Ui.colorName(pickedColor));
        if (source != colorDialog.field) colorDialog.field.setColor(pickedColor);
        if (source != colorDialog.hex) {
            colorDialog.hex.clearFocus();
            colorDialog.hex.setText(format("%06X", 0xFFFFFF & pickedColor));
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private void showPhoto(Bitmap photo) {
        colorDialog.photo.setImageBitmap(photo);
        colorDialog.photo.setVisibility(View.VISIBLE);
        colorDialog.photoHint.setVisibility(View.VISIBLE);
        colorDialog.photo.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_DOWN) v.getParent().requestDisallowInterceptTouchEvent(true);
            float[] at = {event.getX(), event.getY()};
            Matrix inverse = new Matrix();
            if (!colorDialog.photo.getImageMatrix().invert(inverse)) return true;
            inverse.mapPoints(at);
            Drawable d = colorDialog.photo.getDrawable();
            int x = (int) (at[0] * photo.getWidth() / d.getIntrinsicWidth());
            int y = (int) (at[1] * photo.getHeight() / d.getIntrinsicHeight());
            if (x >= 0 && y >= 0 && x < photo.getWidth() && y < photo.getHeight()) pickColor(photo.getPixel(x, y), null);
            return true;
        });
    }

    private void checkPermissionsAndCapture() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, PERMISSION_REQUEST_CODE);
        } else {
            takePicture();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == PERMISSION_REQUEST_CODE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                takePicture();
            } else {
                showToast(R.string.camera_permission_is_required_to_take_photos, Toast.LENGTH_SHORT);
            }
        }
    }

    private void takePicture() {
        if (cameraLauncher != null) {
            cameraLauncher.launch(null);
        }
    }

    // ---------------------------------------------------------------- tags

    @Override
    public void onTagDiscovered(Tag tag) {
        mainHandler.post(() -> handleTag(tag));
    }

    private void handleTag(Tag tag) {
        if (tagBusy || isDestroyed()) return;
        currentTag = tag;
        int problem = TagCheck.problem(tag);
        if (problem == R.string.err_phone || problem == 0) {
            SaveSetting(context, "mifare_works", problem == 0);
            SaveSetting(context, "mifare_failed", problem != 0);
            showNotice();
        }
        if (job == TagJob.NONE) {
            encKey = problem == 0 ? createKey(tag.getId()) : null;
            boolean otherScreen = customDialog != null && customDialog.isShowing() || tagDialog != null && tagDialog.isShowing();
            if (otherScreen) {
                // Those screens have their own buttons and only need the tag to be ready.
                if (problem != 0) showToast(problem, Toast.LENGTH_LONG);
                else executorService.execute(this::unlockTag);
                return;
            }
            if (!GetSetting(context, "autoread", true) || settingsDialog != null && settingsDialog.isShowing()) return;
            openTagSheet(TagJob.READ);
        }
        if (problem != 0) {
            sheetFailed(problem);
            return;
        }
        String id = bytesToHex(tag.getId());
        if (job == TagJob.WRITE && id.equals(firstTagId)) {
            sheet.message.setText(R.string.same_tag);
            return;
        }
        encKey = createKey(tag.getId());
        sheetBusy();
        TagJob now = job;
        executorService.execute(() -> {
            if (!unlockTag()) {
                mainHandler.post(() -> sheetFailed(R.string.err_lost));
                return;
            }
            if (now == TagJob.READ) {
                readForSheet();
            } else if (now == TagJob.ERASE) {
                FormatTag(() -> sheetDone(R.string.tag_erased, R.string.tag_erased_msg), this::sheetFailed);
            } else {
                mainHandler.post(() -> writeForSheet(id));
            }
        });
    }

    /** Finds out which key opens the tag. Returns false when the tag is gone. */
    private boolean unlockTag() {
        try (MifareClassic mfc = MifareClassic.get(currentTag)) {
            mfc.connect();
            encrypted = false;
            for (int i = 0; i < 2 && !encrypted; i++) {
                if (openSector(mfc, 1, encKey, 1)) encrypted = true;
                else if (openSector(mfc, 1, MifareClassic.KEY_DEFAULT, 1)) break;
            }
            return mfc.isConnected();
        } catch (Exception e) {
            encrypted = false;
            return false;
        }
    }

    /** Phones can refuse everything after one failed attempt, so start a fresh connection each time. */
    private static boolean openSector(MifareClassic mfc, int sector, byte[] key, int tries) throws IOException {
        for (int i = 0; i < tries; i++) {
            try {
                if (mfc.authenticateSectorWithKeyA(sector, key)) return true;
            } catch (IOException e) {
                Log.d(TAG, "Sector " + sector + " did not answer", e);
            }
            mfc.close();
            mfc.connect();
        }
        return false;
    }

    private void openTagSheet(TagJob what) {
        if (nfcAdapter == null || !nfcAdapter.isEnabled()) {
            new MaterialAlertDialogBuilder(context)
                    .setMessage(nfcAdapter == null ? R.string.nfc_none : R.string.nfc_off)
                    .setPositiveButton(R.string.close, null)
                    .show();
            return;
        }
        job = what;
        tagBusy = false;
        firstTagId = null;
        tagSheet = new BottomSheetDialog(context);
        sheet = TagSheetBinding.inflate(getLayoutInflater());
        tagSheet.setContentView(sheet.getRoot());
        tagSheet.getBehavior().setSkipCollapsed(true);
        tagSheet.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        tagSheet.setCanceledOnTouchOutside(false);
        tagSheet.setOnDismissListener(d -> {
            job = TagJob.NONE;
            showSelection();
        });
        sheet.secondary.setOnClickListener(v -> tagSheet.dismiss());
        sheetWaiting();
        tagSheet.show();
    }

    private void startWriting(String note) {
        writeNote = note;
        openTagSheet(TagJob.WRITE);
        useTagAlreadyThere();
    }

    /** The phone only announces a tag once, so one that is already lying there needs a nudge. */
    private void useTagAlreadyThere() {
        Tag tag = currentTag;
        if (tag == null || job == TagJob.NONE) return;
        executorService.execute(() -> {
            try (MifareClassic mfc = MifareClassic.get(tag)) {
                mfc.connect();
            } catch (Exception gone) {
                return;
            }
            mainHandler.post(() -> { if (job != TagJob.NONE) handleTag(tag); });
        });
    }

    private void sheetWaiting() {
        tagBusy = false;
        sheet.busy.setVisibility(View.INVISIBLE);
        sheet.steps.setVisibility(job == TagJob.WRITE ? View.VISIBLE : View.GONE);
        if (job == TagJob.WRITE) {
            sheet.title.setText(firstTagId == null ? R.string.hold_tag_1 : R.string.hold_tag_2);
            String what = describe(MaterialName, MaterialColor, MaterialWeight) + (writeNote == null ? "" : ". " + writeNote);
            if (firstTagId == null) sheet.message.setText(getString(R.string.about_to_write, what));
            else sheet.message.setText(R.string.tag_1_ok);
        } else if (job == TagJob.ERASE) {
            sheet.title.setText(R.string.hold_erase);
            sheet.message.setText(R.string.hold_erase_msg);
        } else {
            sheet.title.setText(R.string.hold_read);
            sheet.message.setText(R.string.hold_read_msg);
        }
        step(sheet.step1, firstTagId != null);
        step(sheet.step2, false);
    }

    private void step(TextView view, boolean done) {
        view.setCompoundDrawablesRelativeWithIntrinsicBounds(done ? R.drawable.ic_check : 0, 0, 0, 0);
        view.setTextColor(ContextCompat.getColor(context, done ? R.color.m3_on_surface : R.color.m3_on_surface_variant));
    }

    private void sheetBusy() {
        tagBusy = true;
        sheet.busy.setVisibility(View.VISIBLE);
        sheet.title.setText(job == TagJob.READ ? R.string.reading : job == TagJob.ERASE ? R.string.erasing : R.string.writing);
        sheet.message.setText(R.string.keep_still);
    }

    private void sheetFailed(@StringRes int message) {
        tagBusy = false;
        sheet.busy.setVisibility(View.INVISIBLE);
        sheet.title.setText(message == R.string.err_unknown_msg ? R.string.err_unknown : R.string.that_failed);
        sheet.message.setText(message);
    }

    private void sheetDone(@StringRes int title, @StringRes int message) {
        tagBusy = false;
        job = TagJob.NONE;
        currentTag = null;
        sheet.busy.setVisibility(View.INVISIBLE);
        sheet.title.setText(title);
        sheet.message.setText(message);
        sheet.secondary.setVisibility(View.GONE);
        sheet.primary.setVisibility(View.VISIBLE);
        ((LinearLayout.LayoutParams) sheet.primary.getLayoutParams()).setMarginStart(0);
        sheet.primary.setOnClickListener(v -> tagSheet.dismiss());
    }

    private void writeForSheet(String tagId) {
        tagWriteCount = firstTagId == null ? 0 : 1;
        WriteSpoolData(MaterialID, MaterialColor, GetMaterialLength(MaterialWeight), () -> {
            if (firstTagId != null) {
                step(sheet.step2, true);
                showWrittenSpool();
                sheetDone(R.string.both_written, R.string.stick_them);
                return;
            }
            firstTagId = tagId;
            RecentSpools.Entry e = new RecentSpools.Entry();
            e.materialId = MaterialID;
            e.name = MaterialName;
            e.color = MaterialColor;
            e.size = MaterialWeight;
            e.printer = PrinterType;
            RecentSpools.add(context, e);
            sheetWaiting();
            sheet.secondary.setText(R.string.only_one_tag);
        }, this::sheetFailed);
    }

    private void showWrittenSpool() {
        sheet.picture.setVisibility(View.GONE);
        sheet.spool.setVisibility(View.VISIBLE);
        sheet.spool.setFilament(Ui.parseColor(MaterialColor, Color.GRAY), GetMaterialIntWeight(MaterialWeight));
    }

    private void readForSheet() {
        String data;
        try {
            data = readTagData();
        } catch (Exception e) {
            mainHandler.post(() -> sheetFailed(R.string.err_lost));
            return;
        }
        if (data == null) {
            mainHandler.post(() -> sheetFailed(R.string.err_locked));
            return;
        }
        if (TagInfo.isBlank(data)) {
            mainHandler.post(() -> sheetDone(R.string.err_blank, R.string.err_blank_msg));
            return;
        }
        TagInfo info = TagInfo.parse(data);
        if (info == null) {
            mainHandler.post(() -> sheetFailed(R.string.err_unknown_msg));
            return;
        }
        String known = null;
        for (String p : printerDb) if (p.equalsIgnoreCase(info.printer)) known = p;
        String printer = known == null ? SelectedPrinter : known;
        if (printer != null) {
            filamentDB other = filamentDB.open(context, printer.toLowerCase());
            try {
                Filament f = other.matDB().getFilamentById(info.materialId);
                if (f != null) info.name = f.filamentName;
            } finally {
                other.close();
            }
        }
        mainHandler.post(() -> showTagInfo(info, printer));
    }

    private void showTagInfo(TagInfo info, String printer) {
        String name = info.name == null ? getString(R.string.unknown_filament, info.materialId) : info.name;
        sheetDone(R.string.on_this_tag, R.string.on_this_tag);
        String what = describe(name, info.color, info.size);
        sheet.message.setText(info.printer.isEmpty() ? what : getString(R.string.for_printer, what, printerLabel(info.printer)));
        sheet.picture.setVisibility(View.GONE);
        sheet.spool.setVisibility(View.VISIBLE);
        sheet.spool.setFilament(Ui.parseColor(info.color, Color.GRAY), GetMaterialIntWeight(info.size));
        if (info.name == null) return;
        sheet.secondary.setVisibility(View.VISIBLE);
        sheet.secondary.setText(R.string.close);
        ((LinearLayout.LayoutParams) sheet.primary.getLayoutParams()).setMarginStart(Ui.dp(context, 12));
        sheet.primary.setText(R.string.use_these);
        sheet.primary.setOnClickListener(v -> {
            if (!printer.equals(SelectedPrinter)) selectPrinter(printer);
            MaterialID = info.materialId;
            MaterialWeight = info.size;
            SaveSetting(context, "last_size", info.size);
            setFilamentColor(info.color);
            loadFilament();
            tagSheet.dismiss();
        });
    }

    /** Tags store the printer in lower case. */
    private String printerLabel(String stored) {
        for (String p : printerDb) if (p.equalsIgnoreCase(stored)) return p;
        return stored;
    }

    /** Returns the 96 characters on the tag, or null when the key doesn't fit. */
    private String readTagData() throws IOException {
        try (MifareClassic mfc = MifareClassic.get(currentTag)) {
            mfc.connect();
            byte[] s1Data = new byte[48];
            byte[] s2Data = new byte[48];
            if (!openSector(mfc, 1, encrypted ? encKey : MifareClassic.KEY_DEFAULT, 3)) return null;
            for (int i = 0; i < 3; i++) System.arraycopy(mfc.readBlock(4 + i), 0, s1Data, i * 16, 16);
            if (openSector(mfc, 2, MifareClassic.KEY_DEFAULT, 3)) {
                for (int i = 0; i < 3; i++) System.arraycopy(mfc.readBlock(8 + i), 0, s2Data, i * 16, 16);
            }
            byte[] first = encrypted ? cipherData(2, s1Data) : s1Data;
            return new String(first, StandardCharsets.UTF_8) + new String(s2Data, StandardCharsets.UTF_8);
        }
    }

    String ReadTag() {
        if (currentTag == null) return null;
        try {
            String data = readTagData();
            if (data == null) showToast(R.string.authentication_failed, Toast.LENGTH_SHORT);
            return data;
        } catch (Exception e) {
            return null;
        }
    }

    void WriteTag(String tagData, Runnable onSuccess, FailListener onFail) {
        if (currentTag == null || encKey == null) {
            onFail.onFail(R.string.no_tag_found);
            return;
        }
        executorService.execute(() -> {
            int failed = 0;
            String paddedData = String.format("%-96s", tagData);
            try (MifareClassic mfc = MifareClassic.get(currentTag)) {
                mfc.connect();
                byte[] fullDataBytes = paddedData.getBytes(StandardCharsets.UTF_8);
                byte[] keyS1 = encrypted ? encKey : MifareClassic.KEY_DEFAULT;
                // Check both halves first, so a card with an old owner's key isn't left half written.
                if (!openSector(mfc, 2, MifareClassic.KEY_DEFAULT, 3)) {
                    failed = R.string.err_half_locked;
                } else if (openSector(mfc, 1, keyS1, 3)) {
                    byte[] s1Raw = Arrays.copyOfRange(fullDataBytes, 0, 48);
                    byte[] s1ToDisk = cipherData(1, s1Raw);
                    for (int i = 0; i < 48; i += 16) {
                        mfc.writeBlock(4 + (i / 16), Arrays.copyOfRange(s1ToDisk, i, i + 16));
                    }
                    if (!encrypted) {
                        byte[] trailer = mfc.readBlock(7);
                        System.arraycopy(encKey, 0, trailer, 0, 6);
                        System.arraycopy(encKey, 0, trailer, 10, 6);
                        mfc.writeBlock(7, trailer);
                        encrypted = true;
                    }
                    if (!openSector(mfc, 2, MifareClassic.KEY_DEFAULT, 3)) {
                        failed = R.string.err_half_locked;
                    } else {
                        byte[] s2ToDisk = Arrays.copyOfRange(fullDataBytes, 48, 96); // Plain text
                        for (int i = 0; i < 48; i += 16) {
                            mfc.writeBlock(8 + (i / 16), Arrays.copyOfRange(s2ToDisk, i, i + 16));
                        }
                    }
                } else {
                    failed = R.string.err_locked;
                }
            } catch (Exception e) {
                failed = R.string.err_lost;
            }
            if (failed == 0) {
                try {
                    if (!paddedData.equals(readTagData())) failed = R.string.err_verify;
                } catch (Exception e) {
                    failed = R.string.err_verify;
                }
            }
            if (failed != 0) {
                int message = failed;
                mainHandler.post(() -> onFail.onFail(message));
                return;
            }
            playBeep();
            String writtenUid = bytesToHex(currentTag.getId());
            mainHandler.post(() -> {
                if (GetSetting(context, "enablesm", false)) {
                    tagWriteCount = Math.min(tagWriteCount + 1, 2);
                    writeRfidTagIdToSpoolman(writtenUid, tagWriteCount);
                }
                onSuccess.run();
            });
        });
    }

    /** Clears the tag and puts the factory key back. Runs on the tag thread. */
    private void FormatTag(Runnable onSuccess, FailListener onFail) {
        int failed = 0;
        try (MifareClassic mfc = MifareClassic.get(currentTag)) {
            mfc.connect();
            byte[] zeroData = new byte[16];
            if (openSector(mfc, 1, encrypted ? encKey : MifareClassic.KEY_DEFAULT, 3)) {
                mfc.writeBlock(4, zeroData);
                mfc.writeBlock(5, zeroData);
                mfc.writeBlock(6, zeroData);
                if (encrypted) {
                    byte[] trailer1 = mfc.readBlock(7);
                    System.arraycopy(MifareClassic.KEY_DEFAULT, 0, trailer1, 0, 6);
                    System.arraycopy(MifareClassic.KEY_DEFAULT, 0, trailer1, 10, 6);
                    mfc.writeBlock(7, trailer1);
                    encrypted = false;
                }
                if (openSector(mfc, 2, MifareClassic.KEY_DEFAULT, 3)) {
                    mfc.writeBlock(8, zeroData);
                    mfc.writeBlock(9, zeroData);
                    mfc.writeBlock(10, zeroData);
                }
                playBeep();
            } else {
                failed = R.string.err_locked;
            }
        } catch (Exception e) {
            failed = R.string.err_lost;
        }
        int message = failed;
        mainHandler.post(() -> {
            if (message == 0) onSuccess.run();
            else onFail.onFail(message);
        });
    }

    void WriteSpoolData(String MaterialID, String Color, String Length, Runnable onSuccess, FailListener onFail) {
        String filamentId = "1" + MaterialID;
        String vendorId = "0276";
        String color = "0" + Color;
        String serialNum;
        if (GetSetting(context, "enablesm", false)) {
            serialNum = GetSpoolmanSerialNum();
            if (serialNum == null || serialNum.isEmpty()) {
                onFail.onFail(R.string.no_spools_found);
                return;
            }
        } else {
            serialNum = GetSetting(context, "ser", getString(R.string.def_ser));
        }
        // Fills the encrypted sector up to 48 characters, so the printer name starts in the plain one.
        String reserve = "00000000000000";
        String batch = "A2";
        WriteTag("AB124" + vendorId + batch + filamentId + color + Length + serialNum + reserve + PrinterType, onSuccess, onFail);
    }

    void openCustom() {
        try {
            customDialog = new Dialog(context, R.style.Theme_SpoolID);
            manual = ManualDialogBinding.inflate(getLayoutInflater());
            View rv = manual.getRoot();
            Ui.fullScreen(customDialog, rv, getString(R.string.edit_raw));
            manual.txtmonth.setText(GetSetting(context, "mon", getResources().getString(R.string.def_mon)));
            manual.txtday.setText(GetSetting(context, "day", getResources().getString(R.string.def_day)));
            manual.txtyear.setText(GetSetting(context, "yr", getResources().getString(R.string.def_yr)));
            manual.txtvendor.setText(GetSetting(context, "ven", getResources().getString(R.string.def_ven)));
            manual.txtbatch.setText(GetSetting(context, "bat", getResources().getString(R.string.def_bat)));
            manual.txtmaterial.setText(GetSetting(context, "mat", getResources().getString(R.string.def_mat)));
            manual.txtcolor.setText(GetSetting(context, "col", getResources().getString(R.string.def_col)));
            manual.txtlength.setText(GetSetting(context, "len", getResources().getString(R.string.def_len)));
            manual.txtserial.setText(GetSetting(context, "ser", getResources().getString(R.string.def_ser)));
            manual.txtreserve.setText(GetSetting(context, "res", getResources().getString(R.string.def_res)));
            manual.layoutColor.setEndIconOnClickListener(view -> openPicker(
                    Ui.parseColor(String.valueOf(manual.txtcolor.getText()).replaceFirst("^0", ""), Color.WHITE),
                    hex -> manual.txtcolor.setText(format("0%s", hex))));
            manual.layoutSerial.setEndIconOnClickListener(v -> {
                SecureRandom random = new SecureRandom();
                manual.txtserial.setText(format(Locale.getDefault(), "%06d", random.nextInt(900000)));
            });
            manual.btnread.setOnClickListener(v -> executorService.execute(() -> {
                String tagData = ReadTag();
                if (tagData != null && tagData.length() >= 40) {
                    if (!tagData.startsWith("\0")) {
                        mainHandler.post(() -> {
                            manual.txtmonth.setText(tagData.substring(0, 1).toUpperCase());
                            manual.txtday.setText(tagData.substring(1, 3).toUpperCase());
                            manual.txtyear.setText(tagData.substring(3, 5).toUpperCase());
                            manual.txtvendor.setText(tagData.substring(5, 9).toUpperCase());
                            manual.txtbatch.setText(tagData.substring(9, 11).toUpperCase());
                            manual.txtmaterial.setText(tagData.substring(11, 17).toUpperCase());
                            manual.txtcolor.setText(tagData.substring(17, 24).toUpperCase());
                            manual.txtlength.setText(tagData.substring(24, 28).toUpperCase());
                            manual.txtserial.setText(tagData.substring(28, 34).toUpperCase());
                            manual.txtreserve.setText(tagData.substring(34, 40).toUpperCase());
                            showToast(R.string.data_read_from_tag, Toast.LENGTH_SHORT);
                        });
                    } else {
                        showToast(R.string.unknown_or_empty_tag, Toast.LENGTH_SHORT);
                    }
                } else {
                    showToast(R.string.error_reading_tag, Toast.LENGTH_SHORT);
                }
            }));
            manual.btnwrite.setOnClickListener(v -> {
                if (Objects.requireNonNull(manual.txtmonth.getText()).length() == 1 && Objects.requireNonNull(manual.txtday.getText()).length() == 2 && Objects.requireNonNull(manual.txtyear.getText()).length() == 2
                        && Objects.requireNonNull(manual.txtvendor.getText()).length() == 4 && Objects.requireNonNull(manual.txtbatch.getText()).length() == 2 && Objects.requireNonNull(manual.txtmaterial.getText()).length() == 6
                        && Objects.requireNonNull(manual.txtcolor.getText()).length() == 7 && Objects.requireNonNull(manual.txtlength.getText()).length() == 4
                        && Objects.requireNonNull(manual.txtserial.getText()).length() == 6 && Objects.requireNonNull(manual.txtreserve.getText()).length() == 6) {
                    WriteTag(manual.txtmonth.getText().toString() + manual.txtday.getText().toString() + manual.txtyear.getText().toString()
                            + manual.txtvendor.getText().toString() + manual.txtbatch.getText().toString() + manual.txtmaterial.getText().toString() + manual.txtcolor.getText().toString()
                            + manual.txtlength.getText().toString() + manual.txtserial.getText().toString() + manual.txtreserve.getText().toString(),
                            () -> showToast(R.string.data_written, Toast.LENGTH_SHORT), message -> showToast(message, Toast.LENGTH_LONG));
                    SaveSetting(context, "mon", manual.txtmonth.getText().toString().toUpperCase());
                    SaveSetting(context, "day", manual.txtday.getText().toString().toUpperCase());
                    SaveSetting(context, "yr", manual.txtyear.getText().toString().toUpperCase());
                    SaveSetting(context, "ven", manual.txtvendor.getText().toString().toUpperCase());
                    SaveSetting(context, "bat", manual.txtbatch.getText().toString().toUpperCase());
                    SaveSetting(context, "mat", manual.txtmaterial.getText().toString().toUpperCase());
                    SaveSetting(context, "col", manual.txtcolor.getText().toString().toUpperCase());
                    SaveSetting(context, "len", manual.txtlength.getText().toString().toUpperCase());
                    SaveSetting(context, "ser", manual.txtserial.getText().toString().toUpperCase());
                    SaveSetting(context, "res", manual.txtreserve.getText().toString().toUpperCase());
                } else {
                    showToast(R.string.incorrect_tag_data_length, Toast.LENGTH_SHORT);
                }
            });
            manual.btnrst.setOnClickListener(v -> {
                manual.txtmonth.setText(R.string.def_mon);
                manual.txtday.setText(R.string.def_day);
                manual.txtyear.setText(R.string.def_yr);
                manual.txtvendor.setText(R.string.def_ven);
                manual.txtbatch.setText(R.string.def_bat);
                manual.txtmaterial.setText(R.string.def_mat);
                manual.txtcolor.setText(R.string.def_col);
                manual.txtlength.setText(R.string.def_len);
                manual.txtserial.setText(R.string.def_ser);
                manual.txtreserve.setText(R.string.def_res);
                SaveSetting(context, "mon", Objects.requireNonNull(manual.txtmonth.getText()).toString().toUpperCase());
                SaveSetting(context, "day", Objects.requireNonNull(manual.txtday.getText()).toString().toUpperCase());
                SaveSetting(context, "yr", Objects.requireNonNull(manual.txtyear.getText()).toString().toUpperCase());
                SaveSetting(context, "ven", Objects.requireNonNull(manual.txtvendor.getText()).toString().toUpperCase());
                SaveSetting(context, "bat", Objects.requireNonNull(manual.txtbatch.getText()).toString().toUpperCase());
                SaveSetting(context, "mat", Objects.requireNonNull(manual.txtmaterial.getText()).toString().toUpperCase());
                SaveSetting(context, "col", Objects.requireNonNull(manual.txtcolor.getText()).toString().toUpperCase());
                SaveSetting(context, "len", Objects.requireNonNull(manual.txtlength.getText()).toString().toUpperCase());
                SaveSetting(context, "ser", Objects.requireNonNull(manual.txtserial.getText()).toString().toUpperCase());
                SaveSetting(context, "res", Objects.requireNonNull(manual.txtreserve.getText()).toString().toUpperCase());
                showToast(R.string.values_reset, Toast.LENGTH_SHORT);
            });
            customDialog.show();
        } catch (Exception ignored) {
        }
    }

    void loadTagMemory() {
        try {
            tagDialog = new Dialog(context, R.style.Theme_SpoolID);
            TagDialogBinding tdl = TagDialogBinding.inflate(getLayoutInflater());
            View rv = tdl.getRoot();
            Ui.fullScreen(tagDialog, rv, getString(R.string.tag_memory));
            tdl.btnread.setOnClickListener(v -> readTagMemory(tdl));
            tagView = tdl.recyclerView;
            LinearLayoutManager layoutManager = new LinearLayoutManager(context);
            layoutManager.setOrientation(LinearLayoutManager.VERTICAL);
            layoutManager.scrollToPosition(0);
            tagView.setLayoutManager(layoutManager);
            tagAdapter = new tagAdapter(context, new tagItem[0]);
            tagView.setAdapter(tagAdapter);
            tagDialog.show();
            if (currentTag != null) {
                readTagMemory(tdl);
            }
        } catch (Exception ignored) {
        }
    }

    void readTagMemory(TagDialogBinding tdl) {
        if (currentTag == null) {
            showToast(getString(R.string.no_tag_found), Toast.LENGTH_SHORT);
            return;
        }
        executorService.execute(() -> {
            try (MifareClassic mfc = MifareClassic.get(currentTag)) {
                try {
                    mfc.connect();
                    int sectorCount = mfc.getSectorCount();
                    List<tagItem> found = new ArrayList<>();
                    for (int s = 0; s < sectorCount; s++) {
                        int firstBlock = mfc.sectorToBlock(s);
                        int blockCount = mfc.getBlockCountInSector(s);
                        if (!openSector(mfc, s, s == 1 && encrypted ? encKey : MifareClassic.KEY_DEFAULT, 2)) {
                            tagItem locked = new tagItem();
                            locked.tKey = getString(R.string.memory_blocks, firstBlock, firstBlock + blockCount - 1);
                            locked.tValue = getString(R.string.memory_locked);
                            found.add(locked);
                            continue;
                        }
                        for (int b = 0; b < blockCount; b++) {
                            tagItem item = new tagItem();
                            item.tKey = getString(R.string.memory_block, firstBlock + b, getMifareBlockDefinition(s, b, blockCount));
                            item.tValue = bytesToHex(mfc.readBlock(firstBlock + b)).trim();
                            found.add(item);
                        }
                    }
                    tagItem[] filledItems = found.toArray(new tagItem[0]);
                    mainHandler.post(() -> {
                        tagAdapter = new tagAdapter(context, filledItems);
                        tagAdapter.setHasStableIds(true);
                        tagView.setAdapter(tagAdapter);
                    });
                } catch (Exception ignored) {
                    showToast(getString(R.string.error_reading_tag), Toast.LENGTH_SHORT);
                } finally {
                    try {
                        if (mfc.isConnected()) mfc.close();
                    } catch (Exception ignored) {
                    }
                }
            } catch (Exception ignored) {
                showToast(getString(R.string.no_tag_found), Toast.LENGTH_SHORT);
            }
        });
    }

    // ---------------------------------------------------------------- filament database

    /** Lists are numbered by the second they were made, so a date says more. */
    private String listDate(long version) {
        if (version <= 0) return getString(R.string.version_unknown);
        if (version > 4000000000L) return getString(R.string.version_custom);
        return android.text.format.DateFormat.getMediumDateFormat(context).format(new Date(version * 1000L));
    }

    private String defaultPassword() {
        if (PrinterType.contains("hi")) return "Creality2024";
        return PrinterType.contains("k1") ? "creality_2023" : "creality_2024";
    }

    void openUpdate() {
        try {
            updateDialog = new Dialog(context, R.style.Theme_SpoolID);
            UpdateDialogBinding dl = UpdateDialogBinding.inflate(getLayoutInflater());
            View rv = dl.getRoot();
            Ui.fullScreen(updateDialog, rv, getString(R.string.update_list));
            dl.chkpres.setChecked(GetSetting(context, "preserve", true));
            dl.chkpres.setOnClickListener(v -> {
                SaveSetting(context, "preserve", dl.chkpres.isChecked());
            });
            executorService.execute(() -> {
                try {
                    String searchName = PrinterType;
                    String searchNozzle = "0.4";
                    JSONArray matches = findPrinters(context, searchName, searchNozzle);
                    mainHandler.post(() -> {
                        try {
                            if (matches.length() > 0) {
                                List<PrinterOption> options = new ArrayList<>();
                                for (int i = 0; i < matches.length(); i++) {
                                    JSONObject printer = matches.getJSONObject(i);
                                    String label = printer.getString("name");
                                    options.add(new PrinterOption(label, printer));
                                }
                                ArrayAdapter<PrinterOption> adapter = new ArrayAdapter<>(context, R.layout.spinner_item, options);
                                dl.type.setAdapter(adapter);
                                if (!dl.chkprnt.isChecked() && options.size() > 1) dl.type.setVisibility(View.VISIBLE);
                                if (!dl.chkprnt.isChecked()) dl.imgframe.setVisibility(View.VISIBLE);
                                for (int i = 0; i < adapter.getCount(); i++) {
                                    PrinterOption option = adapter.getItem(i);
                                    if (option != null && option.displayName.equalsIgnoreCase(GetSetting(context, "update_select_" + PrinterType, ""))) {
                                        dl.type.setSelection(i);
                                        break;
                                    }
                                }
                                dl.type.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                                    @Override
                                    public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                                        PrinterOption selected = (PrinterOption) parent.getItemAtPosition(position);
                                        try {
                                            SaveSetting(context, "update_select_" + PrinterType, selected.displayName);
                                            jsonVersion = selected.data.getLong("version");
                                            if (!dl.chkprnt.isChecked())
                                                dl.txtnewver.setText(getString(R.string.printer_version, listDate(jsonVersion)));
                                        } catch (Exception ignored) {
                                        }
                                    }

                                    @Override
                                    public void onNothingSelected(AdapterView<?> parent) {
                                    }
                                });
                            }
                        } catch (Exception ignored) {
                        }
                    });
                } catch (Exception ignored) {
                }
            });

            dl.imgtext.setOnClickListener(v -> {
                PrinterOption selected = (PrinterOption) dl.type.getItemAtPosition(dl.type.getSelectedItemPosition());
                try {
                    new MaterialAlertDialogBuilder(context)
                            .setTitle(selected.data.getString("name") + ", " + listDate(jsonVersion))
                            .setMessage(selected.data.getString("descriptionI18n"))
                            .setPositiveButton(R.string.close, null)
                            .show();
                } catch (Exception ignored) {
                }
            });

            Runnable source = () -> {
                boolean fromPrinter = dl.chkprnt.isChecked();
                int own = fromPrinter ? View.VISIBLE : View.GONE, cloud = fromPrinter ? View.GONE : View.VISIBLE;
                dl.layoutAddress.setVisibility(own);
                dl.layoutPsw.setVisibility(own);
                dl.updatedesc.setVisibility(own);
                dl.btnchk.setVisibility(own);
                dl.imgframe.setVisibility(dl.type.getCount() == 0 ? View.GONE : cloud);
                dl.type.setVisibility(fromPrinter || dl.type.getCount() < 2 ? View.GONE : View.VISIBLE);
                dl.btnupd.setVisibility(cloud);
                dl.txtnewver.setText(fromPrinter ? "" : getString(R.string.printer_version, listDate(jsonVersion)));
                dl.txtmsg.setText("");
            };
            dl.chkprnt.setChecked(GetSetting(context, "fromprinter_" + PrinterType, false));
            dl.chkprnt.setOnCheckedChangeListener((buttonView, isChecked) -> {
                SaveSetting(context, "fromprinter_" + PrinterType, isChecked);
                source.run();
            });
            source.run();

            String sshDefault = defaultPassword();

            dl.txtpsw.setText(GetSetting(context, "psw_" + PrinterType, sshDefault));
            dl.txtaddress.setText(GetSetting(context, "host_" + PrinterType, ""));
            dl.txtcurver.setText(getString(R.string.current_version, listDate(GetSetting(context, "version_" + PrinterType, -1L))));
            dl.txtprinter.setText(SelectedPrinter);

            dl.btnchk.setOnClickListener(v -> {
                String host = Objects.requireNonNull(dl.txtaddress.getText()).toString();
                String psw = Objects.requireNonNull(dl.txtpsw.getText()).toString();
                dl.txtmsg.setTextColor(ContextCompat.getColor(context, R.color.m3_on_surface));
                dl.txtmsg.setText(R.string.checking_for_updates);
                long version = GetSetting(context, "version_" + PrinterType, -1L);
                dl.txtcurver.setText(getString(R.string.current_version, listDate(version)));
                executorService.execute(() -> {
                    try {
                        String json;
                        if (GetSetting(context, "fromprinter_" + PrinterType, false)) {
                            SaveSetting(context, "host_" + PrinterType, host);
                            SaveSetting(context, "psw_" + PrinterType, psw);

                            if (host.isEmpty()) {
                                mainHandler.post(() -> {
                                    dl.txtmsg.setTextColor(ContextCompat.getColor(context, R.color.m3_error));
                                    dl.txtmsg.setText(R.string.please_enter_printer_ip_address);
                                    dl.btnupd.setVisibility(View.GONE);
                                    dl.txtnewver.setText("");
                                });
                                return;
                            }
                            if (psw.isEmpty()) {
                                mainHandler.post(() -> {
                                    dl.txtmsg.setTextColor(ContextCompat.getColor(context, R.color.m3_error));
                                    dl.txtmsg.setText(R.string.please_enter_ssh_password);
                                    dl.btnupd.setVisibility(View.GONE);
                                    dl.txtnewver.setText("");
                                });
                                return;
                            }
                            json = getJsonDB(psw, host, PrinterType, "material_database.json");
                        } else {
                            return;
                        }
                        if (json != null && json.contains("\"kvParam\"")) {
                            JSONObject materials = new JSONObject(json);
                            JSONObject result = new JSONObject(materials.getString("result"));
                            long newVer = result.getLong("version");
                            mainHandler.post(() -> {
                                dl.txtnewver.setText(getString(R.string.printer_version, listDate(newVer)));
                                if (newVer > version) {
                                    dl.btnupd.setVisibility(View.VISIBLE);
                                    dl.txtmsg.setTextColor(ContextCompat.getColor(context, R.color.m3_on_surface));
                                    dl.txtmsg.setText(R.string.update_available);
                                } else {
                                    dl.btnupd.setVisibility(View.GONE);
                                    dl.txtmsg.setTextColor(ContextCompat.getColor(context, R.color.m3_on_surface));
                                    dl.txtmsg.setText(R.string.no_update_available);
                                }
                            });
                        } else {
                            mainHandler.post(() -> {
                                dl.txtmsg.setTextColor(ContextCompat.getColor(context, R.color.m3_error));
                                dl.txtmsg.setText(R.string.unable_to_download_file_from_printer);
                            });
                        }
                    } catch (Exception ignored) {
                    }
                });
            });

            dl.btnupd.setOnClickListener(v -> {
                String host = GetSetting(context, "host_" + PrinterType, "");
                String psw = GetSetting(context, "psw_" + PrinterType, sshDefault);
                dl.txtmsg.setTextColor(ContextCompat.getColor(context, R.color.m3_on_surface));
                dl.txtmsg.setText(R.string.downloading_update);
                dl.btnupd.setEnabled(false);
                executorService.execute(() -> {
                    try {
                        String json;
                        if (GetSetting(context, "fromprinter_" + PrinterType, false)) {
                            if (host.isEmpty()) {
                                mainHandler.post(() -> {
                                    dl.txtmsg.setTextColor(ContextCompat.getColor(context, R.color.m3_error));
                                    dl.txtmsg.setText(R.string.please_enter_printer_ip_address);
                                    dl.btnupd.setVisibility(View.GONE);
                                    dl.txtnewver.setText("");
                                });
                                return;
                            }
                            if (psw.isEmpty()) {
                                mainHandler.post(() -> {
                                    dl.txtmsg.setTextColor(ContextCompat.getColor(context, R.color.m3_error));
                                    dl.txtmsg.setText(R.string.please_enter_ssh_password);
                                    dl.btnupd.setVisibility(View.GONE);
                                    dl.txtnewver.setText("");
                                });
                                return;
                            }
                            json = getJsonDB(psw, host, PrinterType, "material_database.json");
                        } else {
                            json = getJsonDB(context, PrinterType, "0.4");
                        }
                        mainHandler.post(() -> dl.txtmsg.setText(R.string.processing_update));
                        if (json != null && json.contains("\"kvParam\"")) {
                            JSONObject materials = new JSONObject(json);
                            JSONObject result = new JSONObject(materials.getString("result"));
                            long newVer = result.getLong("version");
                            if (!dl.chkpres.isChecked()) matDb.deleteAll();
                            populateDatabase(context, matDb, json, PrinterType);
                            SaveSetting(context, "version_" + PrinterType, newVer);
                            mainHandler.postDelayed(() -> {
                                dl.txtcurver.setText(getString(R.string.current_version, listDate(newVer)));
                                dl.txtmsg.setTextColor(ContextCompat.getColor(context, R.color.m3_on_surface));
                                dl.txtmsg.setText(R.string.update_successful);
                                mainHandler.postDelayed(() -> restartApp(context), 2000);
                            }, 2000);
                        } else {
                            mainHandler.post(() -> {
                                dl.txtmsg.setTextColor(ContextCompat.getColor(context, R.color.m3_error));
                                dl.txtmsg.setText(R.string.unable_to_download_file_from_printer);
                                dl.btnupd.setEnabled(true);
                            });
                        }
                    } catch (Exception e) {
                        mainHandler.post(() -> {
                            dl.txtmsg.setTextColor(ContextCompat.getColor(context, R.color.m3_error));
                            dl.txtmsg.setText(R.string.unable_to_download_file_from_printer);
                            dl.btnupd.setEnabled(true);
                        });
                    }
                });
            });
            updateDialog.show();
        } catch (Exception ignored) {
        }
    }

    void loadEdit(String editId, String editName) {
        try {
            RecyclerView recyclerView;
            jsonAdapter recycleAdapter;
            editDialog = new Dialog(context, R.style.Theme_SpoolID);
            EditDialogBinding edl = EditDialogBinding.inflate(getLayoutInflater());
            View rv = edl.getRoot();
            Ui.fullScreen(editDialog, rv, editName);

            edl.btnsave.setOnClickListener(v -> {
                try {
                    JSONObject info = new JSONObject(GetMaterialInfo(matDb, editId));
                    JSONObject param = info.getJSONObject("kvParam");
                    for (jsonItem jsonItem : jsonItems) {
                        param.put(jsonItem.jKey, jsonItem.jValue);
                    }
                    setMaterialInfo(matDb, editId, info.toString());
                } catch (Exception ignored) {
                }
                editDialog.dismiss();
            });

            recyclerView = edl.recyclerView;
            LinearLayoutManager layoutManager = new LinearLayoutManager(context);
            layoutManager.setOrientation(LinearLayoutManager.VERTICAL);
            layoutManager.scrollToPosition(0);
            recyclerView.setLayoutManager(layoutManager);

            JSONObject info = new JSONObject(GetMaterialInfo(matDb, editId));
            JSONObject param = info.getJSONObject("kvParam");
            jsonItems = new jsonItem[param.length()];
            int i = 0;
            for (Iterator<String> it = param.keys(); it.hasNext(); ) {
                String key = it.next();
                jsonItems[i] = new jsonItem();
                jsonItems[i].jKey = key;
                jsonItems[i].jValue = param.get(key);
                i++;
            }

            recycleAdapter = new jsonAdapter(this, jsonItems);
            recycleAdapter.setHasStableIds(true);
            mainHandler.post(() -> {
                recyclerView.setAdapter(recycleAdapter);
                recyclerView.addOnScrollListener(new RecyclerView.OnScrollListener() {
                    @Override
                    public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                        super.onScrolled(recyclerView, dx, dy);
                        if (Math.abs(dy) > 10) {
                            InputMethodManager imm = (InputMethodManager) context.getSystemService(Context.INPUT_METHOD_SERVICE);
                            if (imm != null) {
                                imm.hideSoftInputFromWindow(recyclerView.getWindowToken(), 0);
                            }
                            View focusedView = recyclerView.getFocusedChild();
                            if (focusedView != null) {
                                focusedView.clearFocus();
                            }
                        }
                    }
                });
            });
            editDialog.show();
        } catch (Exception ignored) {
        }
    }

    void loadAdd(String copyId) {
        try {
            RecyclerView recyclerView;
            jsonAdapter recycleAdapter;
            addDialog = new Dialog(context, R.style.Theme_SpoolID);
            AddDialogBinding adl = AddDialogBinding.inflate(getLayoutInflater());
            View rv = adl.getRoot();
            Ui.fullScreen(addDialog, rv, getString(R.string.copy_filament));

            adl.btnadd.setOnClickListener(v -> {
                try {
                    int maxTemp = 0, minTemp = 0;
                    JSONObject info = new JSONObject(GetMaterialInfo(matDb, copyId));
                    JSONObject base = info.getJSONObject("base");
                    JSONObject kvParam = info.getJSONObject("kvParam");

                    for (jsonItem jsonItem : jsonItems) {
                        Object jsonValue = jsonItem.jValue;
                        if (jsonItem.jKey.equalsIgnoreCase("meterialtype")) {
                            kvParam.put("filament_type", jsonItem.jValue);
                        } else if (jsonItem.jKey.equalsIgnoreCase("brand")) {
                            kvParam.put("filament_vendor", jsonItem.jValue);
                        } else if (jsonItem.jKey.equalsIgnoreCase("maxTemp")) {
                            if (jsonValue instanceof String) {
                                maxTemp = Integer.parseInt((String) jsonValue);
                                kvParam.put("nozzle_temperature_range_high", jsonItem.jValue);
                            } else if (jsonValue instanceof Integer) {
                                maxTemp = (Integer) jsonValue;
                                kvParam.put("nozzle_temperature_range_high", String.valueOf(jsonItem.jValue));
                            }
                        } else if (jsonItem.jKey.equalsIgnoreCase("minTemp")) {
                            if (jsonValue instanceof String) {
                                minTemp = Integer.parseInt((String) jsonValue);
                                kvParam.put("nozzle_temperature_range_low", jsonItem.jValue);
                            } else if (jsonValue instanceof Integer) {
                                minTemp = (Integer) jsonValue;
                                kvParam.put("nozzle_temperature_range_low", String.valueOf(jsonItem.jValue));
                            }
                        } else if (jsonItem.jKey.equalsIgnoreCase("isSoluble")) {
                            kvParam.put("filament_soluble",jsonItem.jValue);
                        } else if (jsonItem.jKey.equalsIgnoreCase("isSupport")) {
                            kvParam.put("filament_is_support",  jsonItem.jValue);
                        }

                        if (jsonItem.jKey.equalsIgnoreCase("brand") || jsonItem.jKey.equalsIgnoreCase("name")
                                || jsonItem.jKey.equalsIgnoreCase("meterialtype") || jsonItem.jKey.equalsIgnoreCase("colors")
                                || jsonItem.jKey.equalsIgnoreCase("id")) {
                            base.put(jsonItem.jKey, jsonItem.jValue);
                        } else {
                            if (jsonItem.jValue instanceof Number) {
                                Number num = (Number) jsonItem.jValue;
                                if (num instanceof Float || num instanceof Double) {
                                    base.put(jsonItem.jKey, jsonItem.jValue);
                                } else if (num instanceof Integer || num instanceof Long || num instanceof Short || num instanceof Byte) {
                                    base.put(jsonItem.jKey, num);
                                } else {
                                    base.put(jsonItem.jKey, jsonItem.jValue);
                                }
                            } else if (jsonItem.jValue instanceof String) {
                                String stringValue = (String) jsonItem.jValue;
                                try {
                                    if (stringValue.equalsIgnoreCase("false") || stringValue.equalsIgnoreCase("true")) {
                                        boolean booleanValue = Boolean.parseBoolean(stringValue);
                                        base.put(jsonItem.jKey, booleanValue);
                                    } else if (stringValue.contains(".") || stringValue.contains("e") || stringValue.contains("E")) {
                                        base.put(jsonItem.jKey, jsonItem.jValue);
                                    } else {
                                        int intValue = Integer.parseInt(stringValue);
                                        base.put(jsonItem.jKey, intValue);
                                    }
                                } catch (Exception ignored) {
                                    base.put(jsonItem.jKey, jsonItem.jValue);
                                }
                            } else if (jsonItem.jValue instanceof Boolean) {
                                boolean booleanValue = (Boolean) jsonItem.jValue;
                                base.put(jsonItem.jKey, booleanValue);
                            } else {
                                base.put(jsonItem.jKey, jsonItem.jValue);
                            }
                        }
                    }

                    if (minTemp > 0 && maxTemp > 0) {
                        kvParam.put("nozzle_temperature", String.valueOf((minTemp + maxTemp) / 2));
                        kvParam.put("nozzle_temperature_initial_layer", String.valueOf((minTemp + maxTemp) / 2));
                    }

                    if (GetMaterialName(matDb, base.get("id").toString()) != null) {
                        showToast("ID: " + base.get("id") + " already exists", Toast.LENGTH_SHORT);
                        return;
                    }
                    if (base.get("id").toString().isBlank() || base.get("id").toString().isEmpty()) {
                        showToast("ID cannot be empty", Toast.LENGTH_SHORT);
                        return;
                    }
                    if (base.get("id").toString().length() != 5) {
                        showToast("ID must be 5 digits", Toast.LENGTH_SHORT);
                        return;
                    }
                    if (base.get("brand").toString().isBlank() || base.get("brand").toString().isEmpty()) {
                        showToast("Brand cannot be empty", Toast.LENGTH_SHORT);
                        return;
                    }
                    if (base.get("name").toString().isBlank() || base.get("name").toString().isEmpty()) {
                        showToast("Name cannot be empty", Toast.LENGTH_SHORT);
                        return;
                    }
                    if (base.get("meterialType").toString().isBlank() || base.get("meterialType").toString().isEmpty()) {
                        showToast("MeterialType cannot be empty", Toast.LENGTH_SHORT);
                        return;
                    }

                    info.put("base", base);
                    addFilament(matDb, info);
                    MaterialID = base.getString("id");
                    setMatDb(PrinterType);
                    if (filamentDialog != null) filamentDialog.dismiss();
                } catch (Exception ignored) {}
                addDialog.dismiss();
            });

            recyclerView = adl.recyclerView;

            LinearLayoutManager layoutManager1 = new LinearLayoutManager(context);
            layoutManager1.setOrientation(LinearLayoutManager.VERTICAL);
            layoutManager1.scrollToPosition(0);
            recyclerView.setLayoutManager(layoutManager1);

            JSONObject info = new JSONObject(GetMaterialInfo(matDb, copyId));
            JSONObject base = info.getJSONObject("base");

            jsonItems = new jsonItem[base.length()];
            int i = 0;
            for (Iterator<String> it = base.keys(); it.hasNext(); ) {
                String key = it.next();
                jsonItems[i] = new jsonItem();
                jsonItems[i].jKey = key;
                jsonItems[i].jValue = base.get(key);
                jsonItems[i].hintValue = base.get(key).toString();
                i++;
            }
            recycleAdapter = new jsonAdapter(this, jsonItems);
            recycleAdapter.setHasStableIds(true);

            mainHandler.post(() -> {
                recyclerView.setAdapter(recycleAdapter);
                recyclerView.addOnScrollListener(new RecyclerView.OnScrollListener() {
                    @Override
                    public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                        super.onScrolled(recyclerView, dx, dy);
                        if (Math.abs(dy) > 10) {
                            InputMethodManager imm = (InputMethodManager) context.getSystemService(Context.INPUT_METHOD_SERVICE);
                            if (imm != null) {
                                imm.hideSoftInputFromWindow(recyclerView.getWindowToken(), 0);
                            }
                            View focusedView = recyclerView.getFocusedChild();
                            if (focusedView != null) {
                                focusedView.clearFocus();
                            }
                        }
                    }
                });
            });
            addDialog.show();
        } catch (Exception ignored) {
        }
    }

    void openUpload() {
        try {
            saveDialog = new Dialog(context, R.style.Theme_SpoolID);
            SaveDialogBinding sdl = SaveDialogBinding.inflate(getLayoutInflater());
            View rv = sdl.getRoot();
            Ui.fullScreen(saveDialog, rv, getString(R.string.upload_list));

            sdl.chkprevent.setOnCheckedChangeListener((buttonView, isChecked) -> SaveSetting(context, "prevent_" + PrinterType, isChecked));
            sdl.chkprevent.setChecked(GetSetting(context, "prevent_" + PrinterType, true));

            sdl.chkreboot.setOnCheckedChangeListener((buttonView, isChecked) -> SaveSetting(context, "reboot_" + PrinterType, isChecked));
            sdl.chkreboot.setChecked(GetSetting(context, "reboot_" + PrinterType, true));

            sdl.chkreset.setOnCheckedChangeListener((buttonView, isChecked) -> {

                if (isChecked) {
                    sdl.btnupload.setText(R.string.reset);
                    sdl.chkreboot.setVisibility(View.GONE);
                    sdl.chkprevent.setVisibility(View.GONE);
                } else {
                    sdl.btnupload.setText(R.string.upload);
                    sdl.chkreboot.setVisibility(View.VISIBLE);
                    sdl.chkprevent.setVisibility(View.VISIBLE);
                }
            });

            String sshDefault = defaultPassword();
            sdl.txtpsw.setText(GetSetting(context, "psw_" + PrinterType, sshDefault));
            sdl.txtaddress.setText(GetSetting(context, "host_" + PrinterType, ""));


            sdl.btnupload.setOnClickListener(v -> {
                String host = Objects.requireNonNull(sdl.txtaddress.getText()).toString();
                String psw = Objects.requireNonNull(sdl.txtpsw.getText()).toString();
                SaveSetting(context, "host_" + PrinterType, host);
                SaveSetting(context, "psw_" + PrinterType, psw);
                boolean reboot = sdl.chkreboot.isChecked();
                sdl.txtmsg.setTextColor(ContextCompat.getColor(context, R.color.m3_on_surface));
                if (sdl.chkreset.isChecked()) {
                    Ui.confirm(context, getString(R.string.upload_list), getString(R.string.reset_warning), R.string.reset, () -> {
                        sdl.txtmsg.setText(R.string.resetting);
                        executorService.execute(() -> {
                            try {
                                restorePrinterDB(context, psw, host, PrinterType);
                                mainHandler.post(() -> {
                                    sdl.txtmsg.setTextColor(ContextCompat.getColor(context, R.color.m3_on_surface));
                                    sdl.txtmsg.setText(R.string.printer_database_has_been_reset);
                                });
                            } catch (Exception ignored) {
                                mainHandler.post(() -> {
                                    sdl.txtmsg.setTextColor(ContextCompat.getColor(context, R.color.m3_error));
                                    sdl.txtmsg.setText(R.string.error_resetting_database);
                                });
                            }
                        });
                    });
                    return;
                }

                final String version;
                if (sdl.chkprevent.isChecked()) {
                    version = "9876543210";
                } else {
                    version = format("%s", GetSetting(context, "version_" + PrinterType, -1L));
                }
                Ui.confirm(context, getString(R.string.upload_list), getString(R.string.upload_warning), R.string.upload, () ->
                executorService.execute(() -> {
                    try {
                        if (host.isEmpty()) {
                            mainHandler.post(() -> {
                                sdl.txtmsg.setTextColor(ContextCompat.getColor(context, R.color.m3_error));
                                sdl.txtmsg.setText(R.string.please_enter_printer_ip_address);
                            });
                            return;
                        }
                        if (psw.isEmpty()) {
                            mainHandler.post(() -> {
                                sdl.txtmsg.setTextColor(ContextCompat.getColor(context, R.color.m3_error));
                                sdl.txtmsg.setText(R.string.please_enter_ssh_password);
                            });
                            return;
                        }
                        mainHandler.post(() -> sdl.txtmsg.setText(R.string.uploading));
                        saveDBToPrinter(matDb, psw, host, PrinterType, version, reboot);
                        mainHandler.post(() -> {
                            sdl.txtmsg.setTextColor(ContextCompat.getColor(context, R.color.m3_on_surface));
                            sdl.txtmsg.setText(R.string.upload_successful);
                        });

                    } catch (Exception ignored) {

                        mainHandler.post(() -> {
                            sdl.txtmsg.setTextColor(ContextCompat.getColor(context, R.color.m3_error));
                            sdl.txtmsg.setText(R.string.error_uploading_to_printer);
                        });

                    }
                }));
            });
            saveDialog.show();
        } catch (Exception ignored) {
        }
    }

    private void setupActivityResultLaunchers() {
        try {
            exportDirectoryChooser = registerForActivityResult(
                    new ActivityResultContracts.StartActivityForResult(),
                    result -> {
                        try {
                            if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                                Uri treeUri = result.getData().getData();
                                if (treeUri != null) {
                                    getContentResolver().takePersistableUriPermission(
                                            treeUri,
                                            Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                                    );
                                    performSAFExport(treeUri);
                                } else {
                                    showToast(R.string.failed_to_get_export_directory, Toast.LENGTH_SHORT);
                                }
                            } else {
                                showToast(R.string.export_cancelled, Toast.LENGTH_SHORT);
                            }
                        } catch (Exception ignored) {}
                    }
            );

            importFileChooser = registerForActivityResult(
                    new ActivityResultContracts.StartActivityForResult(),
                    result -> {
                        try {
                            if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                                Uri fileUri = result.getData().getData();
                                if (fileUri != null) {
                                    performSAFImport(fileUri);
                                } else {
                                    showToast(R.string.failed_to_select_import_file, Toast.LENGTH_SHORT);
                                }
                            } else {
                                showToast(R.string.import_cancelled, Toast.LENGTH_SHORT);
                            }

                        } catch (Exception ignored) {}
                    }
            );

            requestPermissionLauncher = registerForActivityResult(
                    new ActivityResultContracts.RequestPermission(),
                    isGranted -> {
                        try {
                            if (isGranted) {
                                if (pendingAction == ACTION_EXPORT) {
                                    performLegacyExport();
                                } else if (pendingAction == ACTION_IMPORT) {
                                    performLegacyImport();
                                }
                            } else {
                                showToast(R.string.storage_permission_denied_cannot_perform_action, Toast.LENGTH_LONG);
                            }
                            pendingAction = -1;

                        } catch (Exception ignored) {}
                    }
            );

            cameraLauncher = registerForActivityResult(
                    new ActivityResultContracts.TakePicturePreview(),
                    bitmap -> {
                        try {
                            if (bitmap != null && pickerDialog != null && pickerDialog.isShowing()) {
                                showPhoto(bitmap);
                            } else {
                                showToast(R.string.photo_capture_cancelled_or_failed, Toast.LENGTH_SHORT);
                            }
                        } catch (Exception ignored) {}
                    }
            );
        } catch (Exception ignored) {}
    }

    private void checkPermissionAndStartAction(int actionType) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED) {
                if (actionType == ACTION_EXPORT) {
                    performLegacyExport();
                } else {
                    performLegacyImport();
                }
            } else {
                pendingAction = actionType;
                requestPermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE);
            }
        } else {
            if (actionType == ACTION_EXPORT) {
                startSAFExportProcess();
            } else {
                startSAFImportProcess();
            }
        }
    }

    private void startSAFExportProcess() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.putExtra(Intent.EXTRA_TITLE, getString(R.string.select_backup_folder));
        exportDirectoryChooser.launch(intent);
    }

    private void performSAFExport(Uri treeUri) {
        executorService.execute(() -> {
            try {
                File dbFile = filamentDB.getDatabaseFile(context, PrinterType);
                filamentDB.closeInstance();
                DocumentFile pickedDir = DocumentFile.fromTreeUri(context, treeUri);
                if (pickedDir == null || !pickedDir.exists() || !pickedDir.canWrite()) {
                    showToast(R.string.cannot_write_to_selected_directory, Toast.LENGTH_LONG);
                    return;
                }
                String dbBaseName = dbFile.getName().replace(".db", "");
                DocumentFile dbDestFile = pickedDir.createFile("application/octet-stream", dbBaseName + ".db");
                if (dbDestFile != null) {
                    copyFileToUri(context, dbFile, dbDestFile.getUri());
                } else {
                    showToast(R.string.failed_to_create_db_backup_file, Toast.LENGTH_LONG);
                    return;
                }
                showToast(R.string.database_exported_successfully, Toast.LENGTH_LONG);
            } catch (Exception e) {
                showToast(getString(R.string.database_saf_export_failed) + e.getMessage(), Toast.LENGTH_LONG);
            } finally {
                mainHandler.post(() -> setMatDb(PrinterType));
            }
        });
    }

    private void performLegacyExport() {
        executorService.execute(() -> {
            try {
                File dbFile = filamentDB.getDatabaseFile(context, PrinterType);
                filamentDB.closeInstance();
                File downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS);
                if (!downloadsDir.exists()) {
                    boolean val = downloadsDir.mkdirs();
                }
                String dbBaseName = dbFile.getName().replace(".db", "");
                File dbDestFile = new File(downloadsDir, dbBaseName + ".db");
                copyFile(dbFile, dbDestFile);
                showToast(R.string.database_exported_successfully_to_downloads_folder, Toast.LENGTH_LONG);
            } catch (Exception e) {
                showToast(getString(R.string.database_legacy_export_failed) + e.getMessage(), Toast.LENGTH_LONG);
            } finally {
                mainHandler.post(() -> setMatDb(PrinterType));
            }
        });
    }

    private void startSAFImportProcess() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/octet-stream");
        String[] mimeTypes = {"application/x-sqlite3", "application/vnd.sqlite3", "application/octet-stream"};
        intent.putExtra(Intent.EXTRA_MIME_TYPES, mimeTypes);
        importFileChooser.launch(intent);
    }

    private void performSAFImport(Uri sourceUri) {
        if (!Uri.decode(sourceUri.toString()).toLowerCase().contains("material_database_" + PrinterType.toLowerCase())) {
            showToast(format(getString(R.string.incorrect_database_file_selected_the_s_database_is_required), PrinterType.toUpperCase()), Toast.LENGTH_LONG);
            return;
        }
        executorService.execute(() -> {
            try {
                filamentDB.closeInstance();
                File dbFile = filamentDB.getDatabaseFile(context, PrinterType);
                File dbDir = dbFile.getParentFile();
                if (dbDir != null && !dbDir.exists()) {
                    boolean val = dbDir.mkdirs();
                }
                copyUriToFile(context, sourceUri, dbFile);
                mainHandler.post(() -> setMatDb(PrinterType));
                showToast(R.string.database_imported_successfully, Toast.LENGTH_LONG);
            } catch (Exception e) {
                showToast(getString(R.string.database_saf_import_failed) + e.getMessage(), Toast.LENGTH_LONG);
            } finally {
                if (filamentDB.INSTANCE == null) {
                    mainHandler.post(() -> setMatDb(PrinterType));
                }
            }
        });
    }

    private void performLegacyImport() {
        executorService.execute(() -> {
            try {
                filamentDB.closeInstance();

                File dbFile = filamentDB.getDatabaseFile(context, PrinterType);
                File downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
                File sourceDbFile = new File(downloadsDir, dbFile.getName());
                if (!dbFile.getName().toLowerCase().contains("material_database_" + PrinterType.toLowerCase())) {
                    showToast(format(getString(R.string.incorrect_database_file_selected_the_s_database_is_required), PrinterType.toUpperCase()), Toast.LENGTH_LONG);
                    return;
                }
                if (!sourceDbFile.exists()) {
                    showToast(getString(R.string.backup_file_not_found_in_downloads) + sourceDbFile.getName(), Toast.LENGTH_LONG);
                    return;
                }
                File dbDir = dbFile.getParentFile();
                if (dbDir != null && !dbDir.exists()) {
                    boolean val = dbDir.mkdirs();
                }
                copyFile(sourceDbFile, dbFile);
                mainHandler.post(() -> setMatDb(PrinterType));
                showToast(R.string.database_imported_successfully, Toast.LENGTH_LONG);

            } catch (Exception e) {
                showToast(getString(R.string.database_legacy_import_failed) + e.getMessage(), Toast.LENGTH_LONG);
            } finally {
                if (filamentDB.INSTANCE == null) {
                    mainHandler.post(() -> setMatDb(PrinterType));
                }
            }
        });
    }

    // ---------------------------------------------------------------- printers

    void openManage() {
        printerDialog = new Dialog(context, R.style.Theme_SpoolID);
        ManageDialogBinding mdl = ManageDialogBinding.inflate(getLayoutInflater());
        boolean first = printerDb.isEmpty();
        Ui.fullScreen(printerDialog, mdl.getRoot(), getString(first ? R.string.which_printer : R.string.printers));
        mdl.txtmsg.setVisibility(first ? View.VISIBLE : View.GONE);
        mdl.txtmsg.setText(R.string.printers_intro);

        List<String> names = new ArrayList<>(printerDb);
        String[] adding = {null};
        LineAdapter<String>[] adapter = new LineAdapter[1];
        adapter[0] = new LineAdapter<>((line, name) -> {
            boolean added = printerDb.contains(name);
            line.title.setText(name);
            line.action.setVisibility(View.VISIBLE);
            line.action.setText(name.equals(adding[0]) ? R.string.adding : added ? R.string.remove : R.string.add);
            line.action.setTextColor(ContextCompat.getColor(context, added || adding[0] != null ? R.color.m3_on_surface_variant : R.color.m3_on_surface));
            line.getRoot().setOnClickListener(v -> {
                if (adding[0] != null) return;
                if (added) {
                    Ui.confirm(context, getString(R.string.remove_printer, name), getString(R.string.remove_printer_msg), R.string.remove, () -> {
                        removePrinter(name);
                        adapter[0].show(names);
                    });
                    return;
                }
                adding[0] = name;
                adapter[0].show(names);
                addPrinter(name, () -> printerDialog.dismiss(), () -> {
                    adding[0] = null;
                    adapter[0].show(names);
                    mdl.txtmsg.setVisibility(View.VISIBLE);
                    mdl.txtmsg.setText(R.string.unable_to_download_printer_data);
                });
            });
        });
        mdl.list.setLayoutManager(new LinearLayoutManager(context));
        mdl.list.setAdapter(adapter[0]);
        adapter[0].show(names);

        Runnable load = () -> {
            mdl.loading.setVisibility(View.VISIBLE);
            mdl.retry.setVisibility(View.GONE);
            executorService.execute(() -> {
                JSONArray matches = findPrinters(context, printerTypes, "0.4");
                TreeSet<String> found = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
                for (int i = 0; i < matches.length(); i++) {
                    String name = matches.optJSONObject(i).optString("name");
                    // Older versions of the app stored this printer under a shorter name.
                    found.add(name.equalsIgnoreCase("creality hi") && printerDb.contains("HI") ? "HI" : name);
                }
                mainHandler.post(() -> {
                    mdl.loading.setVisibility(View.GONE);
                    if (found.isEmpty()) {
                        mdl.txtmsg.setVisibility(View.VISIBLE);
                        mdl.txtmsg.setText(R.string.no_printer_list);
                        mdl.retry.setVisibility(View.VISIBLE);
                        return;
                    }
                    found.removeAll(names);
                    names.addAll(found);
                    adapter[0].show(names);
                });
            });
        };
        mdl.retry.setOnClickListener(v -> load.run());
        load.run();
        printerDialog.show();
    }

    private void addPrinter(String name, Runnable onDone, Runnable onFail) {
        String type = name.toLowerCase();
        executorService.execute(() -> {
            boolean ok = false;
            try {
                String json = getJsonDB(context, name, "0.4");
                if (json != null && json.contains("\"kvParam\"")) {
                    filamentDB list = filamentDB.open(context, type);
                    populateDatabase(context, list.matDB(), json, type);
                    list.close();
                    new PrinterManager(context).addItem(name);
                    ok = true;
                }
            } catch (Exception e) {
                Log.e(TAG, "Error adding printer", e);
            }
            boolean added = ok;
            mainHandler.post(() -> {
                if (!added) {
                    onFail.run();
                    return;
                }
                printerDb.add(name);
                selectPrinter(name);
                onDone.run();
            });
        });
    }

    private void removePrinter(String name) {
        new PrinterManager(context).removeItem(name);
        printerDb.remove(name);
        if (name.equals(SelectedPrinter)) {
            filamentDB.closeInstance();
            SelectedPrinter = MaterialID = MaterialName = MaterialVendor = null;
            PrinterType = "";
            SaveSetting(context, "printer", "");
        }
        deleteDatabase("material_database_" + name.toLowerCase());
        if (SelectedPrinter == null && !printerDb.isEmpty()) selectPrinter(printerDb.get(0));
        else showSelection();
        showToast(getString(R.string.removed_one, name), Toast.LENGTH_SHORT);
    }

    // ---------------------------------------------------------------- Spoolman

    void writeRfidTagIdToSpoolman(String tagUid, int writeIndex) {
        String spoolIdRaw = GetSetting(context, "sm_spool_id", "").trim();
        if (spoolIdRaw.isEmpty()) return;
        int spoolId;
        try { spoolId = Integer.parseInt(spoolIdRaw); } catch (Exception e) { return; }
        if (spoolId <= 0) return;
        String smHost = GetSetting(context, "smhost", "");
        if (smHost.isEmpty()) return;
        int smPort = GetSetting(context, "smport", 7912);
        String fieldKey = writeIndex == 1 ? "rfid_tag_id_1" : "rfid_tag_id_2";
        String cleanUid = tagUid.toUpperCase().replace(" ", "");
        executorService.execute(() -> {
            try {
                String baseUrl = "http://" + smHost + ":" + smPort + "/api/v1";
                JSONObject extra = new JSONObject();
                extra.put(fieldKey, JSONObject.quote(cleanUid));
                JSONObject patch = new JSONObject();
                patch.put("extra", extra);
                performSmRequest(context, baseUrl + "/spool/" + spoolId, "PATCH", patch.toString());
            } catch (Exception ignored) {
            }
        });
    }

    String GetSpoolmanSerialNum() {
        String idRaw = GetSetting(context, "sm_spool_id", "");
        if (idRaw == null) return null;
        String trimmed = idRaw.trim();
        if (trimmed.isEmpty()) return null;
        try {
            int id = Integer.parseInt(trimmed);
            if (id <= 0 || id > 999999) return null;
            return String.format(Locale.US, "%06d", id);
        } catch (Exception ignored) {
            return null;
        }
    }

    void openSpoolPicker() {
        spoolPickerDialog = new Dialog(context, R.style.Theme_SpoolID);
        SpoolPickerDialogBinding pkl = SpoolPickerDialogBinding.inflate(getLayoutInflater());
        Ui.fullScreen(spoolPickerDialog, pkl.getRoot(), getString(R.string.spool_in_spoolman));
        spoolPickerDialog.show();

        pkl.btnCreate.setOnClickListener(v -> openSpoolAdd());
        pkl.pbLoading.setVisibility(View.VISIBLE);
        pkl.rvSpools.setVisibility(View.GONE);
        pkl.txtError.setVisibility(View.GONE);

        executorService.execute(() -> {
            String smHost = GetSetting(context, "smhost", "");
            int smPort = GetSetting(context, "smport", 7912);
            if (smHost.isEmpty()) {
                mainHandler.post(() -> {
                    pkl.pbLoading.setVisibility(View.GONE);
                    pkl.txtError.setText(R.string.spoolman_host_is_not_set);
                    pkl.txtError.setVisibility(View.VISIBLE);
                });
                return;
            }

            String url = "http://" + smHost + ":" + smPort + "/api/v1/spool?allow_archived=false";
            List<SpoolItem> items = new ArrayList<>();
            String errorMsg = null;

            try {
                String result = performSmRequest(context, url, "GET", null);
                if (result == null) {
                    errorMsg = getString(R.string.failed_to_load_spools);
                } else {
                    JSONArray arr = new JSONArray(result);
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject obj = arr.getJSONObject(i);
                        SpoolItem spool = new SpoolItem();
                        spool.id = obj.getInt("id");
                        spool.remainingWeight = obj.optDouble("remaining_weight", 0);

                        JSONObject filament = obj.optJSONObject("filament");
                        if (filament != null) {
                            String fname = filament.optString("name", "");
                            spool.colorHex = filament.optString("color_hex", null);
                            if (spool.colorHex != null && spool.colorHex.isEmpty()) spool.colorHex = null;

                            JSONObject vendor = filament.optJSONObject("vendor");
                            String vname = vendor != null ? vendor.optString("name", "") : "";
                            spool.filamentName = (!vname.isEmpty() && !fname.isEmpty())
                                ? vname + " · " + fname
                                : (!fname.isEmpty() ? fname : (!vname.isEmpty() ? vname : "Spool #" + spool.id));
                        } else {
                            spool.filamentName = "Spool #" + spool.id;
                        }
                        items.add(spool);
                    }
                }
            } catch (Exception e) {
                errorMsg = getString(R.string.failed_to_load_spools);
            }

            String finalError = errorMsg;
            List<SpoolItem> finalItems = items;
            mainHandler.post(() -> {
                pkl.pbLoading.setVisibility(View.GONE);
                if (finalError != null) {
                    pkl.txtError.setText(finalError);
                    pkl.txtError.setVisibility(View.VISIBLE);
                } else if (finalItems.isEmpty()) {
                    pkl.txtError.setText(R.string.no_spools_found);
                    pkl.txtError.setVisibility(View.VISIBLE);
                } else {
                    LineAdapter<SpoolItem> adapter = new LineAdapter<>((line, spool) -> {
                        line.dot.setVisibility(View.VISIBLE);
                        line.dot.setBackground(Ui.swatch(context, Ui.parseColor(spool.colorHex, Color.LTGRAY), 14));
                        line.title.setText(spool.filamentName);
                        line.sub.setText(spool.remainingWeight > 0
                                ? getString(R.string.grams_left, format(Locale.getDefault(), "%.0f", spool.remainingWeight), spool.id)
                                : getString(R.string.weight_unknown, spool.id));
                        line.getRoot().setOnClickListener(v -> {
                            SaveSetting(context, "sm_spool_id", String.valueOf(spool.id));
                            spoolPickerDialog.dismiss();
                            startWriting(getString(R.string.sm_number, spool.id));
                        });
                    });
                    adapter.show(finalItems);
                    pkl.rvSpools.setLayoutManager(new LinearLayoutManager(context));
                    pkl.rvSpools.setAdapter(adapter);
                    pkl.rvSpools.setVisibility(View.VISIBLE);

                    pkl.etSearch.addTextChangedListener(new TextWatcher() {
                        @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                        @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                            String query = s.toString().trim().toLowerCase();
                            List<SpoolItem> found = new ArrayList<>();
                            for (SpoolItem spool : finalItems) {
                                if (spool.filamentName.toLowerCase().contains(query) || String.valueOf(spool.id).equals(query)) found.add(spool);
                            }
                            adapter.show(found);
                        }
                        @Override public void afterTextChanged(Editable s) {}
                    });
                }
            });
        });

    }

    void openSpoolAdd() {
        if (matDb == null) {
            showToast("Select a printer and filament type first", Toast.LENGTH_SHORT);
            return;
        }
        if (MaterialWeight == null) MaterialWeight = Utils.materialWeights[0];
        spoolDialog = new Dialog(context, R.style.Theme_SpoolID);
        SpoolDialogBinding sdl = SpoolDialogBinding.inflate(getLayoutInflater());
        View rv = sdl.getRoot();
        Ui.fullScreen(spoolDialog, rv, getString(R.string.new_spool_row));

        sdl.containerVendor.setVisibility(View.VISIBLE);
        sdl.containerFilament.setVisibility(View.GONE);
        sdl.containerSpool.setVisibility(View.GONE);

        boolean[] spoolCreated = {false};

        sdl.tabLayout.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                if (spoolCreated[0]) return;
                hideKeyboard(sdl.tabLayout);
                sdl.containerVendor.setVisibility(View.GONE);
                sdl.containerFilament.setVisibility(View.GONE);
                sdl.containerSpool.setVisibility(View.GONE);
                switch (tab.getPosition()) {
                    case 0:
                        sdl.containerVendor.setVisibility(View.VISIBLE);
                        break;
                    case 1:
                        sdl.containerFilament.setVisibility(View.VISIBLE);
                        break;
                    case 2:
                        sdl.containerSpool.setVisibility(View.VISIBLE);
                        break;
                }
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {}

            @Override
            public void onTabReselected(TabLayout.Tab tab) {}
        });

        View.OnClickListener dateListener = v -> {
            TextInputEditText target = (TextInputEditText) v;
            MaterialDatePicker<Long> picker = MaterialDatePicker.Builder.datePicker()
                    .setTitleText("Select Date")
                    .build();
            picker.addOnPositiveButtonClickListener(selection -> {
                SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
                sdf.setTimeZone(TimeZone.getTimeZone("UTC"));
                target.setText(sdf.format(new Date(selection)));
            });
            picker.show(getSupportFragmentManager(), "DATE_PICKER");
        };

        sdl.sFirstUsed.setOnClickListener(dateListener);
        sdl.sLastUsed.setOnClickListener(dateListener);

        sdl.containerMain.setOnClickListener(v -> hideKeyboard(sdl.containerMain));
        sdl.containerButton.setOnClickListener(v -> hideKeyboard(sdl.containerButton));

        sdl.vComment.setText(String.format("Created by %s", context.getString(R.string.app_name)));
        sdl.fComment.setText(String.format("Created by %s", context.getString(R.string.app_name)));
        sdl.sComment.setText(String.format("RFID tagged for %s", SelectedPrinter));

        Filament localData = matDb.getFilamentById(MaterialID);

        if (localData.filamentParam != null && !localData.filamentParam.isEmpty()) {
            try {
                JSONObject root = new JSONObject(localData.filamentParam);
                JSONObject kvParam = root.optJSONObject("kvParam");
                JSONObject base = root.optJSONObject("base");
                if (base != null) {
                    sdl.fMaterial.setText(base.optString("meterialType"));
                    sdl.fDiameter.setText(String.format("%s", base.optDouble("diameter")));
                }
                if (kvParam != null) {
                    if (kvParam.has("nozzle_temperature"))
                        sdl.fTempExtruder.setText(String.format(Locale.getDefault(), "%d", Integer.parseInt(kvParam.getString("nozzle_temperature"))));
                    if (kvParam.has("hot_plate_temp"))
                        sdl.fTempBed.setText(String.format(Locale.getDefault(), "%d", Integer.parseInt(kvParam.getString("hot_plate_temp"))));
                    if (kvParam.has("filament_density"))
                        sdl.fDensity.setText(String.format("%s", kvParam.optDouble("filament_density")));
                }
            } catch (Exception ignored) {
            }
        }

        sdl.vName.setText(MaterialVendor);
        sdl.sRemainingWeight.setText(String.format(Locale.getDefault(), "%d", Utils.GetMaterialIntWeight(MaterialWeight)));
        sdl.sInitialWeight.setText(String.format(Locale.getDefault(), "%d", Utils.GetMaterialIntWeight(MaterialWeight)));
        sdl.fColorHex.setText(MaterialColor);
        sdl.fExternalId.setText(MaterialID);
        String colorName = Ui.colorName(Color.parseColor("#" + MaterialColor));
        sdl.fName.setText(String.format("%s (%s)", MaterialName, colorName));
        String[] directions = new String[] {"coaxial", "longitudinal"};
        ArrayAdapter<String> adapter = new ArrayAdapter<>(context, android.R.layout.simple_dropdown_item_1line, directions);
        sdl.fMultiColorDirection.setAdapter(adapter);

        sdl.btnadd.setOnClickListener(v -> {
            hideKeyboard(v);
            String smHost = GetSetting(context, "smhost", "");
            int smPort = GetSetting(context, "smport", 7912);

            if (!smHost.isEmpty()) {
                String baseUrl = "http://" + smHost + ":" + smPort + "/api/v1";

                executorService.execute(() -> {
                    try {
                        String vendorName = Objects.requireNonNull(sdl.vName.getText()).toString().trim();
                        int vendorId = -1;
                        String vRes = performSmRequest(context, baseUrl + "/vendor", "GET", null);

                        if (vRes != null) {
                            JSONArray vArray = new JSONArray(vRes);
                            for (int i = 0; i < vArray.length(); i++) {
                                JSONObject vo = vArray.getJSONObject(i);
                                if (vo.getString("name").equalsIgnoreCase(vendorName)) {
                                    vendorId = vo.getInt("id");
                                    break;
                                }
                            }
                        }

                        if (vendorId == -1) {
                            JSONObject vBody = new JSONObject();
                            vBody.put("name", vendorName);
                            vBody.put("comment", Objects.requireNonNull(sdl.vComment.getText()).toString());
                            vBody.put("empty_spool_weight", getDoubleOrNull(sdl.vEmptySpoolWeight));
                            vBody.put("external_id", Objects.requireNonNull(sdl.vExternalId.getText()).toString());
                            String newV = performSmRequest(context, baseUrl + "/vendor", "POST", vBody.toString());
                            if (newV != null) vendorId = new JSONObject(newV).getInt("id");
                        }

                        String filamentName = Objects.requireNonNull(sdl.fName.getText()).toString().trim();
                        int filamentId = -1;
                        String fRes = performSmRequest(context, baseUrl + "/filament", "GET", null);
                        if (fRes != null) {
                            JSONArray fArray = new JSONArray(fRes);
                            for (int i = 0; i < fArray.length(); i++) {
                                JSONObject f = fArray.getJSONObject(i);
                                int vIdCheck = f.has("vendor") && !f.isNull("vendor") ? f.getJSONObject("vendor").getInt("id") : -1;
                                if (vIdCheck == vendorId && f.getString("name").equalsIgnoreCase(filamentName)) {
                                    filamentId = f.getInt("id");
                                    break;
                                }
                            }
                        }

                        if (filamentId == -1) {
                            JSONObject fBody = new JSONObject();
                            fBody.put("name", filamentName);
                            fBody.put("vendor_id", vendorId);
                            fBody.put("material", Objects.requireNonNull(sdl.fMaterial.getText()).toString());
                            fBody.put("price", getDoubleOrNull(sdl.fPrice));
                            fBody.put("density", getDoubleOrNull(sdl.fDensity));
                            fBody.put("diameter", getDoubleOrNull(sdl.fDiameter));
                            fBody.put("weight", getDoubleOrNull(sdl.fWeight));
                            fBody.put("spool_weight", getDoubleOrNull(sdl.fSpoolWeight));
                            fBody.put("article_number", Objects.requireNonNull(sdl.fArticleNumber.getText()).toString());
                            fBody.put("comment", Objects.requireNonNull(sdl.fComment.getText()).toString());
                            fBody.put("settings_extruder_temp", getIntOrNull(sdl.fTempExtruder));
                            fBody.put("settings_bed_temp", getIntOrNull(sdl.fTempBed));
                            if (!Objects.requireNonNull(sdl.fMultiColorHexes.getText()).toString().isEmpty()) {
                                fBody.put("multi_color_hexes", sdl.fMultiColorHexes.getText().toString());
                                fBody.put("multi_color_direction", sdl.fMultiColorDirection.getText().toString());
                            }else {
                                fBody.put("color_hex", Objects.requireNonNull(sdl.fColorHex.getText()).toString().replace("#", ""));
                            }
                            fBody.put("external_id", Objects.requireNonNull(sdl.fExternalId.getText()).toString());
                            String newF = performSmRequest(context, baseUrl + "/filament", "POST", fBody.toString());
                            if (newF != null) filamentId = new JSONObject(newF).getInt("id");
                        }

                        if (filamentId != -1) {
                            JSONObject sBody = new JSONObject();
                            sBody.put("filament_id", filamentId);
                            sBody.put("price", getDoubleOrNull(sdl.sPrice));
                            if (!Objects.requireNonNull(sdl.sFirstUsed.getText()).toString().isEmpty())
                            {
                                sBody.put("first_used", Objects.requireNonNull(sdl.sFirstUsed.getText()).toString());
                            }
                            if (!Objects.requireNonNull(sdl.sLastUsed.getText()).toString().isEmpty())
                            {
                                sBody.put("last_used", Objects.requireNonNull(sdl.sLastUsed.getText()).toString());
                            }
                            sBody.put("initial_weight", getDoubleOrNull(sdl.sInitialWeight));
                            if (getDoubleOrNull(sdl.sRemainingWeight) != JSONObject.NULL)
                            {
                                sBody.put("remaining_weight", getDoubleOrNull(sdl.sRemainingWeight));

                            }else if (getDoubleOrNull(sdl.sUsedWeight) != JSONObject.NULL)
                            {
                                sBody.put("used_weight", getDoubleOrNull(sdl.sUsedWeight));
                            }
                            sBody.put("location", Objects.requireNonNull(sdl.sLocation.getText()).toString());
                            sBody.put("lot_nr", Objects.requireNonNull(sdl.sLotNr.getText()).toString());
                            sBody.put("comment", Objects.requireNonNull(sdl.sComment.getText()).toString());
                            sBody.put("archived", sdl.sArchived.isChecked());
                            String ret = performSmRequest(context, baseUrl + "/spool", "POST", sBody.toString());

                            if (ret != null) {
                                int spoolId = -1;
                                try {
                                    JSONObject created = new JSONObject(ret);
                                    spoolId = created.optInt("id", -1);
                                    if (spoolId > 0) {
                                        SaveSetting(context, "sm_spool_id", String.valueOf(spoolId));
                                        tagWriteCount = 0;
                                        final int finalSpoolId = spoolId;
                                        mainHandler.post(() -> {
                                            if (spoolPickerDialog != null) spoolPickerDialog.dismiss();
                                            spoolCreated[0] = true;
                                            spoolDialog.dismiss();
                                            startWriting(getString(R.string.sm_number, finalSpoolId));
                                        });
                                    }
                                } catch (Exception ignored) {
                                }
                            } else {
                                showToast("Failed to create spool", Toast.LENGTH_SHORT);
                            }
                        }

                    } catch (java.net.ConnectException e) {
                        Log.e(TAG, "Cannot reach Spoolman at " + smHost + ":" + smPort, e);
                        showToast("Cannot reach Spoolman at " + smHost + ":" + smPort, Toast.LENGTH_LONG);
                    } catch (Exception e) {
                        Log.e(TAG, "Error adding spool to Spoolman", e);
                        showToast("Error creating spool", Toast.LENGTH_SHORT);
                    }
                });
            } else {
                showToast(getString(R.string.spoolman_host_is_not_set), Toast.LENGTH_SHORT);
            }
        });
        spoolDialog.show();
    }

    private void ensureSpoolmanRfidField(String smHost, int smPort) {
        if (smHost == null || smHost.isEmpty()) return;
        executorService.execute(() -> {
            try {
                String baseUrl = "http://" + smHost + ":" + smPort + "/api/v1";
                String fieldsJson = performSmRequest(context, baseUrl + "/field/spool", "GET", null);
                if (fieldsJson == null) return;
                JSONArray fields = new JSONArray(fieldsJson);
                boolean hasTag1 = false, hasTag2 = false;
                for (int i = 0; i < fields.length(); i++) {
                    String key = fields.getJSONObject(i).optString("key");
                    if ("rfid_tag_id_1".equals(key)) hasTag1 = true;
                    if ("rfid_tag_id_2".equals(key)) hasTag2 = true;
                }
                if (!hasTag1) {
                    JSONObject b = new JSONObject();
                    b.put("name", "RFID Tag ID 1");
                    b.put("field_type", "text");
                    performSmRequest(context, baseUrl + "/field/spool/rfid_tag_id_1", "POST", b.toString());
                }
                if (!hasTag2) {
                    JSONObject b = new JSONObject();
                    b.put("name", "RFID Tag ID 2");
                    b.put("field_type", "text");
                    performSmRequest(context, baseUrl + "/field/spool/rfid_tag_id_2", "POST", b.toString());
                }
            } catch (Exception ignored) {
            }
        });
    }

    // ---------------------------------------------------------------- settings

    public void openSettings() {
        settingsDialog = new Dialog(context, R.style.Theme_SpoolID);
        SettingsDialogBinding sdl = SettingsDialogBinding.inflate(getLayoutInflater());
        Ui.fullScreen(settingsDialog, sdl.getRoot(), getString(R.string.settings));

        sdl.printersValue.setText(printerDb.isEmpty() ? getString(R.string.none_yet) : TextUtils.join(", ", printerDb));
        sdl.rowPrinters.setOnClickListener(v -> {
            settingsDialog.dismiss();
            openManage();
        });
        boolean hasPrinter = MaterialID != null;
        for (View row : new View[]{sdl.rowUpdate, sdl.rowUpload, sdl.rowExport, sdl.rowImport}) {
            row.setEnabled(hasPrinter);
            row.setAlpha(hasPrinter ? 1f : 0.4f);
        }
        sdl.rowUpdate.setOnClickListener(v -> openUpdate());
        sdl.rowUpload.setOnClickListener(v -> openUpload());
        sdl.rowExport.setOnClickListener(v -> Ui.confirm(context, getString(R.string.export_database),
                getString(R.string.backup_s_database_material_database_s_db, SelectedPrinter, PrinterType),
                R.string.export, () -> checkPermissionAndStartAction(ACTION_EXPORT)));
        sdl.rowImport.setOnClickListener(v -> Ui.confirm(context, getString(R.string.import_database),
                getString(R.string.restore_s_database, SelectedPrinter),
                R.string.simport, () -> checkPermissionAndStartAction(ACTION_IMPORT)));

        sdl.supportText.setText(nfcAdapter == null ? R.string.nfc_none
                : GetSetting(context, "mifare_failed", false) ? R.string.nfc_failed
                : GetSetting(context, "mifare_works", false) ? R.string.nfc_proven
                : mifareListed() ? R.string.nfc_lists : R.string.nfc_maybe);
        sdl.readswitch.setChecked(GetSetting(context, "autoread", true));
        sdl.readswitch.setOnCheckedChangeListener((b, on) -> SaveSetting(context, "autoread", on));
        sdl.launchswitch.setChecked(GetSetting(context, "autoLaunch", true));
        sdl.launchswitch.setOnCheckedChangeListener((b, on) -> {
            setNfcLaunchMode(context, on);
            SaveSetting(context, "autoLaunch", on);
        });
        sdl.rowErase.setOnClickListener(v -> openTagSheet(TagJob.ERASE));
        sdl.rowManual.setOnClickListener(v -> openCustom());
        sdl.rowMemory.setOnClickListener(v -> loadTagMemory());

        boolean spoolman = GetSetting(context, "enablesm", false);
        sdl.spoolswitch.setChecked(spoolman);
        sdl.smFields.setVisibility(spoolman ? View.VISIBLE : View.GONE);
        sdl.smhost.setText(GetSetting(context, "smhost", ""));
        sdl.smport.setText(String.valueOf(GetSetting(context, "smport", 7912)));
        sdl.spoolswitch.setOnCheckedChangeListener((b, on) -> {
            sdl.smFields.setVisibility(on ? View.VISIBLE : View.GONE);
            SaveSetting(context, "enablesm", on);
        });

        int[] themes = {R.id.themeSystem, R.id.themeLight, R.id.themeDark};
        sdl.themes.check(themes[GetSetting(context, "theme", GetSetting(context, "enabledm", false) ? 2 : 0)]);
        sdl.themes.addOnButtonCheckedListener((group, id, checked) -> {
            if (!checked) return;
            int theme = id == R.id.themeDark ? 2 : id == R.id.themeLight ? 1 : 0;
            SaveSetting(context, "theme", theme);
            setThemeMode(theme);
        });
        sdl.lnkOriginalApp.setOnClickListener(v -> openLink("https://github.com/koen01/cftag"));
        sdl.lnkK2Rfid.setOnClickListener(v -> openLink("https://github.com/DnG-Crafts/K2-RFID"));

        settingsDialog.setOnDismissListener(d -> {
            String host = String.valueOf(sdl.smhost.getText()).trim();
            int port;
            try {
                port = Integer.parseInt(String.valueOf(sdl.smport.getText()).trim());
            } catch (NumberFormatException e) {
                port = 7912;
            }
            SaveSetting(context, "smhost", host);
            SaveSetting(context, "smport", port);
            if (!isDestroyed() && GetSetting(context, "enablesm", false)) ensureSpoolmanRfidField(host, port);
        });
        settingsDialog.show();
    }

    private void openLink(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (ActivityNotFoundException e) {
            showToast(url, Toast.LENGTH_LONG);
        }
    }

    private void showToast(final Object content, final int duration) {
        mainHandler.post(() -> {
            try {
                if (currentToast != null) currentToast.cancel();
                if (content instanceof Integer) {
                    currentToast = Toast.makeText(context, (Integer) content, duration);
                } else if (content instanceof String) {
                    currentToast = Toast.makeText(context, (String) content, duration);
                } else {
                    currentToast = Toast.makeText(context, String.valueOf(content), duration);
                }
                currentToast.show();
            } catch (Exception ignored) {
            }
        });
    }

    /** TextWatcher for when only the new text matters. */
    private static final class AfterText implements TextWatcher {
        private final Consumer<String> then;

        AfterText(Consumer<String> then) { this.then = then; }

        @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
        @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
        @Override public void afterTextChanged(Editable s) { then.accept(s.toString()); }
    }
}
