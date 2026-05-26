package com.tia.medical;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.content.Context;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONException;
import org.json.JSONObject;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import javax.xml.parsers.DocumentBuilderFactory;

public class MainActivity extends Activity {
    private static final int BG = Color.rgb(10, 22, 40);
    private static final int SURFACE = Color.rgb(17, 29, 53);
    private static final int SURFACE_2 = Color.rgb(22, 35, 64);
    private static final int TEXT = Color.rgb(226, 232, 240);
    private static final int MUTED = Color.rgb(148, 163, 184);
    private static final int TEAL = Color.rgb(0, 191, 165);
    private static final int DANGER = Color.rgb(239, 68, 68);
    private static final int IMPORT_REQUEST = 91;
    private static final int EXPORT_REQUEST = 92;
    private static final String DATASET_PREFIX = "dataset_";
    private static final String DATASET_SUFFIX = ".csv";

    private final List<String> columns = new ArrayList<>();
    private final List<String> cleanColumns = new ArrayList<>();
    private final List<String> selectedColumns = new ArrayList<>();
    private final List<DataRow> rows = new ArrayList<>();
    private final List<DataRow> visibleRows = new ArrayList<>();
    private final Map<String, JSONObject> manualData = new HashMap<>();
    private final Map<String, EditText> manualInputs = new LinkedHashMap<>();
    private final Map<String, Button> quickInputs = new LinkedHashMap<>();
    private final Map<String, String> activeFilters = new LinkedHashMap<>();
    private final Set<String> selectedRows = new LinkedHashSet<>();
    private final String[] quickFields = {"DM", "HTA", "IMC", "C-NP", "C-SP", "C-O", "Primera Infancia", "Infancia", "Juventud", "Adultez", "Vejez", "PSI", "SO", "SOH", "PSA", "ETS", "CCV", "AV", "Mamografia", "Laboratorios", "PNF"};
    private final String[] textFields = {"Consulta", "Analisis / Evolucion", "Hallazgos", "Educacion en Salud", "Compromisos", "Observaciones"};

    private SharedPreferences prefs;
    private LinearLayout root;
    private LinearLayout content;
    private TextView title;
    private TextView subtitle;
    private EditText searchInput;
    private RowAdapter adapter;
    private DataRow currentRow;
    private List<DataRow> pendingExport = new ArrayList<>();
    private String currentDatasetId = "sin_archivo";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("tia_data", MODE_PRIVATE);
        loadManualData();
        loadSelectedRows();
        showLoadingScreen("Cargando base...");
        new Thread(() -> {
            String error = null;
            try {
                loadInitialDatabase();
            } catch (Exception e) {
                error = e.getMessage();
            }
            String finalError = error;
            runOnUiThread(() -> {
                if (finalError != null) Toast.makeText(this, "No se pudo cargar la base: " + finalError, Toast.LENGTH_LONG).show();
                showRowsScreen();
            });
        }).start();
    }

    @Override
    public void onBackPressed() {
        if (currentRow != null) {
            currentRow = null;
            showRowsScreen();
        } else {
            super.onBackPressed();
        }
    }

    private void baseScreen(String mainTitle, String sub) {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        setContentView(root);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(16), dp(14), dp(16), dp(10));
        top.setBackgroundColor(SURFACE);
        root.addView(top, new LinearLayout.LayoutParams(-1, -2));

        ImageView logo = new ImageView(this);
        logo.setImageResource(getResources().getIdentifier("ic_launcher", "drawable", getPackageName()));
        top.addView(logo, margins(dp(42), dp(42), 0, 0, 12, 0));

        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        title = label(mainTitle, 20, TEXT, true);
        subtitle = label(sub, 13, MUTED, false);
        titles.addView(title);
        titles.addView(subtitle);
        top.addView(titles, new LinearLayout.LayoutParams(0, -2, 1));

        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        root.addView(content, new LinearLayout.LayoutParams(-1, 0, 1));
    }

    private void showLoadingScreen(String message) {
        baseScreen("TIA Medical", "Base configurable");
        TextView loading = label(message, 18, TEXT, true);
        loading.setGravity(Gravity.CENTER);
        content.setGravity(Gravity.CENTER);
        content.addView(loading, new LinearLayout.LayoutParams(-1, -2));
    }

    private void showRowsScreen() {
        currentRow = null;
        baseScreen("TIA Medical", rows.size() + " filas cargadas");

        LinearLayout stats = row();
        stats.setPadding(dp(12), dp(12), dp(12), dp(6));
        stats.addView(statBox("Filas", String.valueOf(rows.size())));
        stats.addView(statBox("Columnas", String.valueOf(columns.size())));
        stats.addView(statBox("Listas", String.valueOf(selectedRowsInCurrentBase())));
        content.addView(stats);

        LinearLayout uploadPanel = new LinearLayout(this);
        uploadPanel.setOrientation(LinearLayout.VERTICAL);
        uploadPanel.setPadding(dp(14), dp(12), dp(14), dp(12));
        uploadPanel.setBackgroundColor(SURFACE_2);
        TextView uploadTitle = label("Subir archivo de datos", 16, TEXT, true);
        TextView uploadSub = label("Carga un CSV o XLSX desde este celular y aplica los mismos filtros.", 12, MUTED, false);
        Button uploadBtn = button("Seleccionar archivo", TEAL, Color.BLACK);
        uploadBtn.setOnClickListener(v -> pickDatabaseFile());
        uploadPanel.addView(uploadTitle);
        uploadPanel.addView(uploadSub);
        uploadPanel.addView(uploadBtn, margins(-1, -2, 0, 10, 0, 0));
        content.addView(uploadPanel, margins(-1, -2, 12, 6, 12, 8));

        addSavedFilesPanel();

        searchInput = new EditText(this);
        searchInput.setHint(selectedColumns.isEmpty() ? "Buscar por nombre, cedula o cualquier dato" : "Buscar sobre titulos seleccionados");
        searchInput.setSingleLine(true);
        searchInput.setTextColor(TEXT);
        searchInput.setHintTextColor(MUTED);
        searchInput.setTextSize(14);
        searchInput.setPadding(dp(14), dp(10), dp(14), dp(10));
        searchInput.setBackgroundColor(SURFACE_2);
        content.addView(searchInput, margins(-1, -2, 12, 4, 12, 6));

        LinearLayout config = row();
        config.setPadding(dp(12), dp(4), dp(12), dp(8));
        Button importBtn = button("Subir", TEAL, Color.BLACK);
        importBtn.setOnClickListener(v -> pickDatabaseFile());
        Button columnsBtn = button("Escoger titulos", SURFACE_2, TEXT);
        columnsBtn.setOnClickListener(v -> showColumnChooser());
        Button filtersBtn = button("Filtros", SURFACE_2, TEXT);
        filtersBtn.setOnClickListener(v -> showFilterChooser());
        config.addView(importBtn, new LinearLayout.LayoutParams(0, -2, 1));
        config.addView(columnsBtn, new LinearLayout.LayoutParams(0, -2, 1));
        config.addView(filtersBtn, new LinearLayout.LayoutParams(0, -2, 1));
        content.addView(config);

        ListView list = new ListView(this);
        list.setDividerHeight(0);
        list.setCacheColorHint(Color.TRANSPARENT);
        list.setBackgroundColor(BG);
        adapter = new RowAdapter();
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, view, position, id) -> showDetailScreen(visibleRows.get(position)));
        list.setOnItemLongClickListener((parent, view, position, id) -> {
            toggleSelected(visibleRows.get(position));
            return true;
        });
        content.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout actions = row();
        actions.setPadding(dp(12), dp(8), dp(12), dp(12));
        Button exportSelected = button("Exportar listas", TEAL, Color.BLACK);
        exportSelected.setOnClickListener(v -> exportRows(selectedVisibleRows()));
        Button clear = button("Borrar notas", DANGER, Color.WHITE);
        clear.setOnClickListener(v -> confirmClear());
        actions.addView(exportSelected, new LinearLayout.LayoutParams(0, -2, 1));
        actions.addView(clear, new LinearLayout.LayoutParams(0, -2, 1));
        content.addView(actions);

        searchInput.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) { renderList(); }
            public void afterTextChanged(Editable s) {}
        });
        renderList();
    }

    private void addSavedFilesPanel() {
        List<String> files = savedDatasetFiles();
        if (files.isEmpty()) return;

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(14), dp(12), dp(14), dp(12));
        panel.setBackgroundColor(SURFACE_2);
        panel.addView(label("Archivos en edicion", 15, TEXT, true));
        panel.addView(label("Toca para continuar. Mantén presionado para eliminar.", 12, MUTED, false));

        for (String file : files) {
            Button item = button(datasetDisplayName(file), file.equals(currentDatasetId) ? TEAL : SURFACE, file.equals(currentDatasetId) ? Color.BLACK : TEXT);
            item.setOnClickListener(v -> loadSavedDataset(file));
            item.setOnLongClickListener(v -> {
                confirmDeleteDataset(file);
                return true;
            });
            panel.addView(item, margins(-1, -2, 0, 8, 0, 0));
        }

        content.addView(panel, margins(-1, -2, 12, 0, 12, 8));
    }

    private void renderList() {
        String q = searchInput == null ? "" : clean(searchInput.getText().toString());
        visibleRows.clear();
        for (DataRow row : rows) {
            if (passesActiveFilters(row) && (q.isEmpty() || rowMatches(row, q))) visibleRows.add(row);
        }
        Collections.sort(visibleRows, Comparator.comparing(this::primaryText));
        subtitle.setText(visibleRows.size() + " filas filtradas" + (activeFilters.isEmpty() ? "" : " | filtros activos"));
        if (adapter != null) adapter.notifyDataSetChanged();
    }

    private boolean rowMatches(DataRow row, String query) {
        List<String> scanColumns = selectedColumns.isEmpty() ? columns : selectedColumns;
        for (String col : scanColumns) {
            if (clean(row.values.get(col)).contains(query)) return true;
        }
        return false;
    }

    private boolean passesActiveFilters(DataRow row) {
        for (Map.Entry<String, String> filter : activeFilters.entrySet()) {
            String value = filter.getValue();
            if (value == null || value.trim().isEmpty()) continue;
            if (!clean(row.values.get(filter.getKey())).contains(clean(value))) return false;
        }
        return true;
    }

    private void showColumnChooser() {
        if (columns.isEmpty()) {
            Toast.makeText(this, "Primero carga una base de datos", Toast.LENGTH_SHORT).show();
            return;
        }
        boolean[] checked = new boolean[columns.size()];
        for (int i = 0; i < columns.size(); i++) checked[i] = selectedColumns.contains(columns.get(i));
        String[] labels = columns.toArray(new String[0]);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Titulos a ver y filtrar")
                .setMultiChoiceItems(labels, checked, (dlg, which, isChecked) -> checked[which] = isChecked)
                .setNegativeButton("Cancelar", null)
                .setNeutralButton("Todo", null)
                .setPositiveButton("Aplicar", (dlg, which) -> {
                    selectedColumns.clear();
                    for (int i = 0; i < checked.length; i++) if (checked[i]) selectedColumns.add(columns.get(i));
                    saveSelectedColumns();
                    showRowsScreen();
                })
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            ListView list = dialog.getListView();
            boolean allSelected = true;
            for (boolean item : checked) if (!item) allSelected = false;
            for (int i = 0; i < checked.length; i++) {
                checked[i] = !allSelected;
                list.setItemChecked(i, checked[i]);
            }
        }));
        dialog.show();
    }

    private void showFilterChooser() {
        if (columns.isEmpty()) {
            Toast.makeText(this, "Primero carga una base de datos", Toast.LENGTH_SHORT).show();
            return;
        }
        List<String> filterColumns = selectedColumns.isEmpty() ? columns : selectedColumns;
        ScrollView scroll = new ScrollView(this);
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(16), dp(8), dp(16), dp(8));
        scroll.addView(form);

        Map<String, EditText> filterInputs = new LinkedHashMap<>();
        for (String column : filterColumns) {
            TextView label = label(cleanTitle(column), 12, MUTED, false);
            EditText input = new EditText(this);
            input.setSingleLine(true);
            input.setText(activeFilters.containsKey(column) ? activeFilters.get(column) : "");
            input.setHint("Contiene...");
            input.setTextColor(TEXT);
            input.setHintTextColor(MUTED);
            input.setBackgroundColor(SURFACE_2);
            input.setPadding(dp(10), dp(8), dp(10), dp(8));
            filterInputs.put(column, input);
            form.addView(label);
            form.addView(input, margins(-1, -2, 0, 4, 0, 10));
        }

        new AlertDialog.Builder(this)
                .setTitle("Filtros acumulados")
                .setView(scroll)
                .setNegativeButton("Cancelar", null)
                .setNeutralButton("Limpiar", (dialog, which) -> {
                    activeFilters.clear();
                    renderList();
                })
                .setPositiveButton("Aplicar", (dialog, which) -> {
                    activeFilters.clear();
                    for (Map.Entry<String, EditText> entry : filterInputs.entrySet()) {
                        String value = entry.getValue().getText().toString().trim();
                        if (!value.isEmpty()) activeFilters.put(entry.getKey(), value);
                    }
                    renderList();
                })
                .show();
    }

    private void showDetailScreen(DataRow row) {
        hideKeyboard();
        currentRow = row;
        manualInputs.clear();
        quickInputs.clear();
        baseScreen(primaryText(row), "Fila " + row.position);

        ScrollView scroll = new ScrollView(this);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(12), dp(12), dp(12), dp(24));
        scroll.addView(body);
        content.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        section(body, "Columnas seleccionadas");
        List<String> focusColumns = selectedColumns.isEmpty() ? columns : selectedColumns;
        for (String col : focusColumns) body.addView(infoLine(cleanTitle(col), row.values.get(col)));

        section(body, "Seleccion rapida SI / NO");
        addQuickFields(body);

        section(body, "Campos clinicos de texto");
        for (String field : textFields) addMultiline(body, fieldKey(field), field);
        fillManual(row.id);

        LinearLayout actions = row();
        actions.setPadding(dp(12), dp(8), dp(12), dp(12));
        Button back = button("Volver", SURFACE_2, TEXT);
        back.setOnClickListener(v -> showRowsScreen());
        Button mark = button(selectedRows.contains(row.id) ? "Quitar lista" : "Lista", SURFACE_2, TEXT);
        mark.setOnClickListener(v -> {
            saveCurrent(false);
            toggleSelected(row);
            showDetailScreen(row);
        });
        Button save = button("Guardar", TEAL, Color.BLACK);
        save.setOnClickListener(v -> saveCurrent(true));
        actions.addView(back, new LinearLayout.LayoutParams(0, -2, 1));
        actions.addView(mark, new LinearLayout.LayoutParams(0, -2, 1));
        actions.addView(save, new LinearLayout.LayoutParams(0, -2, 1));
        content.addView(actions);
    }

    private void saveCurrent(boolean leaveDetail) {
        if (currentRow == null) return;
        JSONObject json = new JSONObject();
        try {
            for (Map.Entry<String, Button> e : quickInputs.entrySet()) json.put(e.getKey(), quickValue(e.getValue().getText().toString()));
            for (Map.Entry<String, EditText> e : manualInputs.entrySet()) json.put(e.getKey(), e.getValue().getText().toString());
            manualData.put(currentRow.id, json);
            persistManualData();
            if (leaveDetail) {
                Toast.makeText(this, "Registro guardado", Toast.LENGTH_SHORT).show();
                showRowsScreen();
            }
        } catch (JSONException e) {
            Toast.makeText(this, "Error guardando: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void pickDatabaseFile() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        startActivityForResult(intent, IMPORT_REQUEST);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == IMPORT_REQUEST && resultCode == RESULT_OK && data != null) {
            Uri uri = data.getData();
            showLoadingScreen("Importando base...");
            new Thread(() -> {
                String error = null;
                try {
                    String text = readUri(uri);
                    currentDatasetId = saveImportedDatabase(text, uri);
                    loadCsvText(text);
                } catch (Exception e) {
                    error = e.getMessage();
                }
                String finalError = error;
                runOnUiThread(() -> {
                    if (finalError != null) Toast.makeText(this, "No se pudo importar: " + finalError, Toast.LENGTH_LONG).show();
                    showRowsScreen();
                });
            }).start();
            return;
        }

        if (requestCode == EXPORT_REQUEST && resultCode == RESULT_OK && data != null) {
            Uri uri = data.getData();
            try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                out.write(buildXlsx(pendingExport));
                Toast.makeText(this, "Excel exportado", Toast.LENGTH_LONG).show();
            } catch (Exception e) {
                Toast.makeText(this, "Error exportando: " + e.getMessage(), Toast.LENGTH_LONG).show();
            }
        }
    }

    private void loadInitialDatabase() throws IOException {
        loadInitialEmpty();
    }

    private void loadCsvText(String text) {
        columns.clear();
        cleanColumns.clear();
        selectedColumns.clear();
        rows.clear();
        visibleRows.clear();
        activeFilters.clear();

        List<List<String>> parsed = parseCsv(text);
        if (parsed.size() < 2) return;

        columns.addAll(uniqueHeaders(parsed.get(0)));
        for (String column : columns) cleanColumns.add(clean(column));
        for (int i = 1; i < parsed.size(); i++) {
            List<String> values = parsed.get(i);
            DataRow row = new DataRow();
            row.position = i;
            row.id = currentDatasetId + "_fila_" + i + "_" + rowFingerprint(values);
            for (int c = 0; c < columns.size(); c++) row.values.put(columns.get(c), c < values.size() ? values.get(c).trim() : "");
            rows.add(row);
        }
        loadSelectedColumns();
        if (selectedColumns.isEmpty()) selectUsefulDefaultColumns();
    }

    private void selectUsefulDefaultColumns() {
        String[] preferred = {"nombre", "documento", "cedula", "hogar", "vereda", "sector", "responsable", "medico", "fecha", "mes"};
        for (String word : preferred) {
            for (int i = 0; i < columns.size(); i++) {
                String column = columns.get(i);
                if (!selectedColumns.contains(column) && cleanColumns.get(i).contains(word)) selectedColumns.add(column);
                if (selectedColumns.size() >= 8) break;
            }
            if (selectedColumns.size() >= 8) break;
        }
        for (String column : columns) {
            if (selectedColumns.size() >= 6) break;
            if (!selectedColumns.contains(column)) selectedColumns.add(column);
        }
        saveSelectedColumns();
    }

    private String readUri(Uri uri) throws IOException {
        byte[] bytes;
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            bytes = readAllBytes(in);
        }
        if (bytes.length > 4 && bytes[0] == 'P' && bytes[1] == 'K') {
            return parseXlsx(bytes);
        }
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private byte[] readAllBytes(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int read;
        while ((read = in.read(buffer)) != -1) {
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }

    private String parseXlsx(byte[] bytes) throws IOException {
        Map<String, byte[]> entries = new HashMap<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (!entry.isDirectory()) entries.put(entry.getName(), readAllBytes(zip));
            }
        }

        List<String> sharedStrings = new ArrayList<>();
        byte[] sharedXml = entries.get("xl/sharedStrings.xml");
        if (sharedXml != null) {
            Document sharedDoc = parseXml(sharedXml);
            NodeList items = sharedDoc.getElementsByTagName("si");
            for (int i = 0; i < items.getLength(); i++) {
                Element si = (Element) items.item(i);
                NodeList texts = si.getElementsByTagName("t");
                StringBuilder value = new StringBuilder();
                for (int t = 0; t < texts.getLength(); t++) value.append(texts.item(t).getTextContent());
                sharedStrings.add(value.toString());
            }
        }

        String sheetName = entries.containsKey("xl/worksheets/sheet1.xml") ? "xl/worksheets/sheet1.xml" : null;
        if (sheetName == null) {
            for (String name : entries.keySet()) {
                if (name.startsWith("xl/worksheets/sheet") && name.endsWith(".xml")) {
                    sheetName = name;
                    break;
                }
            }
        }
        if (sheetName == null) throw new IOException("El XLSX no tiene hoja de calculo");

        Document sheetDoc = parseXml(entries.get(sheetName));
        NodeList rowNodes = sheetDoc.getElementsByTagName("row");
        List<List<String>> table = new ArrayList<>();
        int maxColumns = 0;
        for (int r = 0; r < rowNodes.getLength(); r++) {
            Element rowElement = (Element) rowNodes.item(r);
            NodeList cells = rowElement.getElementsByTagName("c");
            List<String> row = new ArrayList<>();
            for (int c = 0; c < cells.getLength(); c++) {
                Element cell = (Element) cells.item(c);
                int index = cellIndex(cell.getAttribute("r"));
                while (row.size() <= index) row.add("");
                row.set(index, cellValue(cell, sharedStrings));
            }
            maxColumns = Math.max(maxColumns, row.size());
            table.add(row);
        }

        StringBuilder csv = new StringBuilder();
        for (List<String> row : table) {
            while (row.size() < maxColumns) row.add("");
            appendPlainCsvRow(csv, row);
        }
        return csv.toString();
    }

    private Document parseXml(byte[] xml) throws IOException {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(false);
            return factory.newDocumentBuilder().parse(new ByteArrayInputStream(xml));
        } catch (Exception e) {
            throw new IOException("No se pudo leer el XLSX", e);
        }
    }

    private int cellIndex(String ref) {
        int index = 0;
        for (int i = 0; i < ref.length(); i++) {
            char ch = Character.toUpperCase(ref.charAt(i));
            if (ch < 'A' || ch > 'Z') break;
            index = index * 26 + (ch - 'A' + 1);
        }
        return Math.max(0, index - 1);
    }

    private String cellValue(Element cell, List<String> sharedStrings) {
        String type = cell.getAttribute("t");
        if ("inlineStr".equals(type)) {
            NodeList texts = cell.getElementsByTagName("t");
            StringBuilder value = new StringBuilder();
            for (int i = 0; i < texts.getLength(); i++) value.append(texts.item(i).getTextContent());
            return value.toString();
        }
        NodeList values = cell.getElementsByTagName("v");
        if (values.getLength() == 0) return "";
        String raw = values.item(0).getTextContent();
        if ("s".equals(type)) {
            try {
                int index = Integer.parseInt(raw);
                if (index >= 0 && index < sharedStrings.size()) return sharedStrings.get(index);
            } catch (NumberFormatException ignored) {}
        }
        return raw;
    }

    private void appendPlainCsvRow(StringBuilder sb, List<String> values) {
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) sb.append(',');
            String value = values.get(i) == null ? "" : values.get(i);
            sb.append('"').append(value.replace("\"", "\"\"")).append('"');
        }
        sb.append('\n');
    }

    private String saveImportedDatabase(String text, Uri source) throws IOException {
        String name = DATASET_PREFIX + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + "_" + safeFileName(source == null ? "base" : source.getLastPathSegment()) + DATASET_SUFFIX;
        try (OutputStream out = openFileOutput(name, MODE_PRIVATE)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        }
        return name;
    }

    private String readSavedDataset(String fileName) throws IOException {
        try (InputStream in = openFileInput(fileName);
             BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line).append('\n');
            return sb.toString();
        }
    }

    private void loadSavedDataset(String fileName) {
        showLoadingScreen("Abriendo archivo guardado...");
        new Thread(() -> {
            String error = null;
            try {
                currentDatasetId = fileName;
                loadCsvText(readSavedDataset(fileName));
            } catch (Exception e) {
                error = e.getMessage();
            }
            String finalError = error;
            runOnUiThread(() -> {
                if (finalError != null) Toast.makeText(this, "No se pudo abrir: " + finalError, Toast.LENGTH_LONG).show();
                showRowsScreen();
            });
        }).start();
    }

    private List<String> savedDatasetFiles() {
        List<String> out = new ArrayList<>();
        for (String file : fileList()) {
            if (file.startsWith(DATASET_PREFIX) && file.endsWith(DATASET_SUFFIX)) out.add(file);
        }
        Collections.sort(out);
        return out;
    }

    private void confirmDeleteDataset(String fileName) {
        new AlertDialog.Builder(this)
                .setTitle("Eliminar archivo")
                .setMessage("Se eliminara este archivo guardado de la app: " + datasetDisplayName(fileName))
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Eliminar", (dialog, which) -> {
                    deleteFile(fileName);
                    if (fileName.equals(currentDatasetId)) loadInitialEmpty();
                    showRowsScreen();
                })
                .show();
    }

    private void loadInitialEmpty() {
        currentDatasetId = "sin_archivo";
        columns.clear();
        cleanColumns.clear();
        selectedColumns.clear();
        rows.clear();
        visibleRows.clear();
        activeFilters.clear();
    }

    private String safeFileName(String raw) {
        String value = raw == null ? "base" : raw;
        value = value.replaceAll("[^a-zA-Z0-9._-]+", "_");
        if (value.length() > 40) value = value.substring(value.length() - 40);
        return value.isEmpty() ? "base" : value;
    }

    private String datasetDisplayName(String fileName) {
        String value = fileName;
        if (value.startsWith(DATASET_PREFIX)) value = value.substring(DATASET_PREFIX.length());
        if (value.endsWith(DATASET_SUFFIX)) value = value.substring(0, value.length() - DATASET_SUFFIX.length());
        return value.replace('_', ' ');
    }

    private List<List<String>> parseCsv(String text) {
        List<List<String>> parsedRows = new ArrayList<>();
        List<String> parsedRow = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '"') {
                if (quoted && i + 1 < text.length() && text.charAt(i + 1) == '"') {
                    cell.append('"');
                    i++;
                } else {
                    quoted = !quoted;
                }
            } else if (c == ',' && !quoted) {
                parsedRow.add(cell.toString());
                cell.setLength(0);
            } else if ((c == '\n' || c == '\r') && !quoted) {
                if (c == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') i++;
                parsedRow.add(cell.toString());
                cell.setLength(0);
                if (!(parsedRow.size() == 1 && parsedRow.get(0).isEmpty())) parsedRows.add(parsedRow);
                parsedRow = new ArrayList<>();
            } else {
                cell.append(c);
            }
        }
        if (cell.length() > 0 || !parsedRow.isEmpty()) {
            parsedRow.add(cell.toString());
            parsedRows.add(parsedRow);
        }
        return parsedRows;
    }

    private List<String> uniqueHeaders(List<String> headers) {
        Map<String, Integer> seen = new HashMap<>();
        List<String> out = new ArrayList<>();
        for (String header : headers) {
            String base = header == null ? "" : header.trim();
            if (base.isEmpty()) base = "columna";
            int count = seen.containsKey(base) ? seen.get(base) + 1 : 1;
            seen.put(base, count);
            out.add(count == 1 ? base : base + " " + count);
        }
        return out;
    }

    private String primaryText(DataRow row) {
        for (String col : selectedColumns) {
            String value = row.values.get(col);
            if (value != null && !value.trim().isEmpty()) return value.trim();
        }
        for (String col : columns) {
            String value = row.values.get(col);
            if (value != null && !value.trim().isEmpty()) return value.trim();
        }
        return "Fila " + row.position;
    }

    private String secondaryText(DataRow row) {
        List<String> parts = new ArrayList<>();
        for (String col : selectedColumns) {
            String value = row.values.get(col);
            if (value != null && !value.trim().isEmpty() && !value.equals(primaryText(row))) {
                parts.add(cleanTitle(col) + ": " + value.trim());
            }
            if (parts.size() >= 3) break;
        }
        return parts.isEmpty() ? "Sin datos visibles" : join(parts, " | ");
    }

    private String rowFingerprint(List<String> values) {
        int hash = 17;
        for (String value : values) hash = 31 * hash + (value == null ? 0 : value.hashCode());
        return String.valueOf(Math.abs(hash));
    }

    private void exportRows(List<DataRow> dataRows) {
        if (dataRows.isEmpty()) {
            Toast.makeText(this, "No hay filas para exportar", Toast.LENGTH_SHORT).show();
            return;
        }
        pendingExport = dataRows;
        String date = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        intent.putExtra(Intent.EXTRA_TITLE, "TIA_Filtrado_" + date + ".xlsx");
        startActivityForResult(intent, EXPORT_REQUEST);
    }

    private String buildExcelHtml(List<DataRow> dataRows) {
        List<String> exportColumns = selectedColumns.isEmpty() ? columns : selectedColumns;
        StringBuilder sb = new StringBuilder();
        sb.append("<html><head><meta charset=\"UTF-8\"></head><body><table border=\"1\">");
        List<String> headers = new ArrayList<>(exportColumns);
        headers.addAll(Arrays.asList(quickFields));
        headers.addAll(Arrays.asList(textFields));
        appendHtmlRow(sb, headers, true);
        for (DataRow row : dataRows) {
            List<String> values = new ArrayList<>();
            for (String col : exportColumns) values.add(row.values.get(col));
            JSONObject note = manualData.get(row.id);
            for (String field : quickFields) values.add(note == null ? "" : note.optString(fieldKey(field), ""));
            for (String field : textFields) values.add(note == null ? "" : note.optString(fieldKey(field), ""));
            appendHtmlRow(sb, values, false);
        }
        sb.append("</table></body></html>");
        return sb.toString();
    }

    private byte[] buildXlsx(List<DataRow> dataRows) throws IOException {
        List<String> exportColumns = selectedColumns.isEmpty() ? columns : selectedColumns;
        List<String> headers = new ArrayList<>(exportColumns);
        headers.addAll(Arrays.asList(quickFields));
        headers.addAll(Arrays.asList(textFields));

        List<List<String>> table = new ArrayList<>();
        table.add(headers);
        for (DataRow row : dataRows) {
            List<String> values = new ArrayList<>();
            for (String col : exportColumns) values.add(row.values.get(col));
            JSONObject note = manualData.get(row.id);
            for (String field : quickFields) values.add(note == null ? "" : note.optString(fieldKey(field), ""));
            for (String field : textFields) values.add(note == null ? "" : note.optString(fieldKey(field), ""));
            table.add(values);
        }

        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(output)) {
            zipEntry(zip, "[Content_Types].xml", contentTypesXml());
            zipEntry(zip, "_rels/.rels", rootRelsXml());
            zipEntry(zip, "xl/workbook.xml", workbookXml());
            zipEntry(zip, "xl/_rels/workbook.xml.rels", workbookRelsXml());
            zipEntry(zip, "xl/worksheets/sheet1.xml", sheetXml(table));
            zipEntry(zip, "docProps/core.xml", coreXml());
            zipEntry(zip, "docProps/app.xml", appXml());
        }
        return output.toByteArray();
    }

    private void zipEntry(ZipOutputStream zip, String name, String content) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private String sheetXml(List<List<String>> table) {
        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>");
        sb.append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetData>");
        for (int r = 0; r < table.size(); r++) {
            sb.append("<row r=\"").append(r + 1).append("\">");
            List<String> row = table.get(r);
            for (int c = 0; c < row.size(); c++) {
                sb.append("<c r=\"").append(columnName(c)).append(r + 1).append("\" t=\"inlineStr\"><is><t>");
                sb.append(escapeXml(row.get(c) == null ? "" : row.get(c)));
                sb.append("</t></is></c>");
            }
            sb.append("</row>");
        }
        sb.append("</sheetData></worksheet>");
        return sb.toString();
    }

    private String columnName(int index) {
        StringBuilder name = new StringBuilder();
        int value = index + 1;
        while (value > 0) {
            int rem = (value - 1) % 26;
            name.insert(0, (char) ('A' + rem));
            value = (value - 1) / 26;
        }
        return name.toString();
    }

    private String escapeXml(String value) {
        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }

    private String contentTypesXml() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
                + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
                + "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
                + "<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>"
                + "<Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>"
                + "<Override PartName=\"/docProps/core.xml\" ContentType=\"application/vnd.openxmlformats-package.core-properties+xml\"/>"
                + "<Override PartName=\"/docProps/app.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.extended-properties+xml\"/>"
                + "</Types>";
    }

    private String rootRelsXml() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/>"
                + "<Relationship Id=\"rId2\" Type=\"http://schemas.openxmlformats.org/package/2006/relationships/metadata/core-properties\" Target=\"docProps/core.xml\"/>"
                + "<Relationship Id=\"rId3\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/extended-properties\" Target=\"docProps/app.xml\"/>"
                + "</Relationships>";
    }

    private String workbookXml() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">"
                + "<sheets><sheet name=\"Exportado\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>";
    }

    private String workbookRelsXml() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet1.xml\"/>"
                + "</Relationships>";
    }

    private String coreXml() {
        String now = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).format(new Date());
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<cp:coreProperties xmlns:cp=\"http://schemas.openxmlformats.org/package/2006/metadata/core-properties\" xmlns:dc=\"http://purl.org/dc/elements/1.1/\" xmlns:dcterms=\"http://purl.org/dc/terms/\" xmlns:dcmitype=\"http://purl.org/dc/dcmitype/\" xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\">"
                + "<dc:creator>TIA Medical</dc:creator><cp:lastModifiedBy>TIA Medical</cp:lastModifiedBy>"
                + "<dcterms:created xsi:type=\"dcterms:W3CDTF\">" + now + "</dcterms:created>"
                + "<dcterms:modified xsi:type=\"dcterms:W3CDTF\">" + now + "</dcterms:modified>"
                + "</cp:coreProperties>";
    }

    private String appXml() {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<Properties xmlns=\"http://schemas.openxmlformats.org/officeDocument/2006/extended-properties\" xmlns:vt=\"http://schemas.openxmlformats.org/officeDocument/2006/docPropsVTypes\">"
                + "<Application>TIA Medical</Application></Properties>";
    }

    private void appendHtmlRow(StringBuilder sb, List<String> values, boolean header) {
        sb.append("<tr>");
        String tag = header ? "th" : "td";
        for (String value : values) {
            sb.append("<").append(tag).append(">")
                    .append(escapeHtml(value == null ? "" : value))
                    .append("</").append(tag).append(">");
        }
        sb.append("</tr>");
    }

    private String escapeHtml(String value) {
        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    private void loadManualData() {
        manualData.clear();
        try {
            JSONObject root = new JSONObject(prefs.getString("records", "{}"));
            if (root.names() == null) return;
            for (int i = 0; i < root.names().length(); i++) {
                String key = root.names().getString(i);
                manualData.put(key, root.getJSONObject(key));
            }
        } catch (Exception ignored) {}
    }

    private void persistManualData() throws JSONException {
        JSONObject root = new JSONObject();
        for (Map.Entry<String, JSONObject> e : manualData.entrySet()) root.put(e.getKey(), e.getValue());
        prefs.edit().putString("records", root.toString()).apply();
    }

    private void loadSelectedColumns() {
        Set<String> available = new LinkedHashSet<>(columns);
        String saved = prefs.getString("selected_columns", "");
        if (saved.trim().isEmpty()) return;
        for (String item : saved.split("\\|", -1)) {
            if (available.contains(item)) selectedColumns.add(item);
        }
    }

    private void saveSelectedColumns() {
        prefs.edit().putString("selected_columns", join(selectedColumns, "|")).apply();
    }

    private void loadSelectedRows() {
        selectedRows.clear();
        String saved = prefs.getString("selected_rows", "");
        if (saved.trim().isEmpty()) return;
        selectedRows.addAll(Arrays.asList(saved.split("\\|", -1)));
        selectedRows.remove("");
    }

    private void saveSelectedRows() {
        prefs.edit().putString("selected_rows", join(new ArrayList<>(selectedRows), "|")).apply();
    }

    private void fillManual(String rowId) {
        JSONObject saved = manualData.get(rowId);
        if (saved == null) return;
        for (Map.Entry<String, Button> e : quickInputs.entrySet()) setQuickButton(e.getValue(), saved.optString(e.getKey(), ""));
        for (Map.Entry<String, EditText> e : manualInputs.entrySet()) e.getValue().setText(saved.optString(e.getKey(), ""));
    }

    private void confirmClear() {
        new AlertDialog.Builder(this)
                .setTitle("Borrar notas")
                .setMessage("Se eliminaran las notas guardadas en este celular. La base cargada no se borra.")
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Borrar", (d, w) -> {
                    manualData.clear();
                    prefs.edit().remove("records").apply();
                    showRowsScreen();
                }).show();
    }

    private void toggleSelected(DataRow row) {
        if (selectedRows.contains(row.id)) {
            selectedRows.remove(row.id);
            Toast.makeText(this, "Fila quitada de listas", Toast.LENGTH_SHORT).show();
        } else {
            selectedRows.add(row.id);
            Toast.makeText(this, "Fila marcada como lista", Toast.LENGTH_SHORT).show();
        }
        saveSelectedRows();
        if (adapter != null) adapter.notifyDataSetChanged();
    }

    private List<DataRow> selectedVisibleRows() {
        List<DataRow> out = new ArrayList<>();
        for (DataRow row : visibleRows) if (selectedRows.contains(row.id)) out.add(row);
        if (out.isEmpty()) {
            Toast.makeText(this, "Marca filas listas con pulsacion larga o desde el detalle", Toast.LENGTH_LONG).show();
        }
        return out;
    }

    private int selectedRowsInCurrentBase() {
        int count = 0;
        for (DataRow row : rows) if (selectedRows.contains(row.id)) count++;
        return count;
    }

    private TextView statBox(String label, String value) {
        TextView text = label(value + "\n" + label, 13, TEXT, true);
        text.setGravity(Gravity.CENTER);
        text.setBackgroundColor(SURFACE_2);
        text.setPadding(dp(6), dp(10), dp(6), dp(10));
        text.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
        return text;
    }

    private void section(LinearLayout form, String text) {
        TextView section = label(text.toUpperCase(Locale.ROOT), 12, TEAL, true);
        form.addView(section, margins(-1, -2, 0, 18, 0, 8));
    }

    private View infoLine(String left, String right) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundColor(SURFACE_2);
        box.setPadding(dp(12), dp(10), dp(12), dp(10));
        TextView title = label(left, 11, TEAL, true);
        TextView value = label(right == null || right.trim().isEmpty() ? "-" : right.trim(), 14, TEXT, false);
        box.addView(title);
        box.addView(value);
        box.setLayoutParams(margins(-1, -2, 0, 0, 0, 8));
        return box;
    }

    private void addQuickFields(LinearLayout form) {
        for (String field : quickFields) {
            Button toggle = button(field + ": -", SURFACE_2, TEXT);
            toggle.setGravity(Gravity.CENTER);
            toggle.setOnClickListener(v -> cycleQuickButton((Button) v));
            quickInputs.put(fieldKey(field), toggle);
            form.addView(toggle, margins(-1, -2, 0, 4, 0, 6));
        }
    }

    private void cycleQuickButton(Button button) {
        String current = quickValue(button.getText().toString());
        if (current.isEmpty()) {
            setQuickButton(button, "SI");
        } else if ("SI".equals(current)) {
            setQuickButton(button, "NO");
        } else {
            setQuickButton(button, "");
        }
    }

    private void setQuickButton(Button button, String value) {
        String label = button.getText().toString();
        int idx = label.indexOf(':');
        String name = idx >= 0 ? label.substring(0, idx) : label;
        String normalized = value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
        if (!"SI".equals(normalized) && !"NO".equals(normalized)) normalized = "";
        button.setText(name + ": " + (normalized.isEmpty() ? "-" : normalized));
        if ("SI".equals(normalized)) {
            button.setBackgroundColor(TEAL);
            button.setTextColor(Color.BLACK);
        } else if ("NO".equals(normalized)) {
            button.setBackgroundColor(DANGER);
            button.setTextColor(Color.WHITE);
        } else {
            button.setBackgroundColor(SURFACE_2);
            button.setTextColor(TEXT);
        }
    }

    private String quickValue(String label) {
        int idx = label.lastIndexOf(':');
        if (idx < 0) return "";
        String value = label.substring(idx + 1).trim().toUpperCase(Locale.ROOT);
        return ("SI".equals(value) || "NO".equals(value)) ? value : "";
    }

    private void addMultiline(LinearLayout form, String key, String hint) {
        TextView label = label(hint, 12, MUTED, false);
        EditText input = new EditText(this);
        input.setMinLines(3);
        input.setGravity(Gravity.TOP);
        input.setTextColor(TEXT);
        input.setHintTextColor(MUTED);
        input.setTextSize(14);
        input.setBackgroundColor(SURFACE_2);
        input.setPadding(dp(12), dp(10), dp(12), dp(10));
        manualInputs.put(key, input);
        form.addView(label);
        form.addView(input, margins(-1, -2, 0, 4, 0, 10));
    }

    private String fieldKey(String field) {
        String normalized = Normalizer.normalize(field == null ? "" : field, Normalizer.Form.NFD);
        normalized = normalized.replaceAll("\\p{M}", "");
        return normalized.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_|_$", "");
    }

    private Button button(String text, int bg, int fg) {
        Button button = new Button(this);
        button.setText(text);
        button.setTextColor(fg);
        button.setTextSize(12);
        button.setAllCaps(false);
        button.setBackgroundColor(bg);
        return button;
    }

    private TextView label(String text, int sp, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(sp);
        view.setTextColor(color);
        if (bold) view.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        return view;
    }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    private LinearLayout.LayoutParams margins(int w, int h, int l, int t, int r, int b) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(w, h);
        lp.setMargins(dp(l), dp(t), dp(r), dp(b));
        return lp;
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private String clean(String value) {
        String normalized = Normalizer.normalize(value == null ? "" : value, Normalizer.Form.NFD);
        normalized = normalized.replaceAll("\\p{M}", "");
        return normalized.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    private String cleanTitle(String value) {
        return value == null ? "" : value.replace('\n', ' ').replaceAll("\\s+", " ").trim();
    }

    private String join(List<String> values, String separator) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) sb.append(separator);
            sb.append(values.get(i));
        }
        return sb.toString();
    }

    private void hideKeyboard() {
        View view = getCurrentFocus();
        if (view != null) ((InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(view.getWindowToken(), 0);
    }

    private class RowAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return visibleRows.size();
        }

        @Override
        public Object getItem(int position) {
            return visibleRows.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, android.view.ViewGroup parent) {
            DataRow dataRow = visibleRows.get(position);
            LinearLayout card = new LinearLayout(MainActivity.this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(14), dp(12), dp(14), dp(12));
            card.setBackgroundColor(SURFACE_2);

            LinearLayout top = row();
            TextView main = label(primaryText(dataRow), 16, TEXT, true);
            String state = selectedRows.contains(dataRow.id) ? "LISTA" : (manualData.containsKey(dataRow.id) ? "DATOS" : "FILA " + dataRow.position);
            int stateColor = selectedRows.contains(dataRow.id) || manualData.containsKey(dataRow.id) ? TEAL : MUTED;
            TextView status = label(state, 11, stateColor, true);
            top.addView(main, new LinearLayout.LayoutParams(0, -2, 1));
            top.addView(status);
            card.addView(top);
            card.addView(label(secondaryText(dataRow), 12, MUTED, false));

            LinearLayout outer = new LinearLayout(MainActivity.this);
            outer.setPadding(dp(12), dp(6), dp(12), dp(6));
            outer.addView(card, new LinearLayout.LayoutParams(-1, -2));
            return outer;
        }
    }

    private static class DataRow {
        int position;
        String id;
        final Map<String, String> values = new LinkedHashMap<>();
    }
}
