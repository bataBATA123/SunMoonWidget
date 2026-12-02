package com.sunmoon.widget;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Arrays;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** One-time manual location setup (also used as the widget's configure screen). */
public class MainActivity extends Activity {

    private static final Object[][] PRESETS = {
            {"ירושלים", 31.7683, 35.2137},
            {"תל אביב", 32.0853, 34.7818},
            {"חיפה", 32.7940, 34.9896},
            {"באר שבע", 31.2518, 34.7913},
            {"אילת", 29.5577, 34.9519},
            {"צפת", 32.9646, 35.4960},
    };

    private EditText nameField, latField, lonField;
    private Spinner tzSpinner;
    private String[] tzIds;
    private ImageView preview;
    private int widgetId = AppWidgetManager.INVALID_APPWIDGET_ID;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setResult(RESULT_CANCELED);
        if (getIntent().getExtras() != null) {
            widgetId = getIntent().getExtras().getInt(AppWidgetManager.EXTRA_APPWIDGET_ID,
                    AppWidgetManager.INVALID_APPWIDGET_ID);
        }

        Prefs p = Prefs.load(this);
        int dp = Math.round(getResources().getDisplayMetrics().density);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setPadding(20 * dp, 24 * dp, 20 * dp, 24 * dp);

        TextView title = new TextView(this);
        title.setText("זריחה ושקיעה – הגדרת מיקום");
        title.setTextSize(22);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        TextView hint = new TextView(this);
        hint.setText("הזינו את המיקום פעם אחת. אפשר להדביק קואורדינטות מ-Google Maps (למשל 31.7683, 35.2137) בשדה קו הרוחב.");
        hint.setPadding(0, 6 * dp, 0, 12 * dp);
        root.addView(hint);

        preview = new ImageView(this);
        preview.setAdjustViewBounds(true);
        root.addView(preview, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        root.addView(label("ערים מוכנות", dp));
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(3);
        for (Object[] city : PRESETS) {
            Button b = new Button(this);
            b.setText((String) city[0]);
            b.setAllCaps(false);
            b.setOnClickListener(v -> {
                nameField.setText((String) city[0]);
                latField.setText(String.valueOf(city[1]));
                lonField.setText(String.valueOf(city[2]));
                selectTz("Asia/Jerusalem");
                refreshPreview();
            });
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            lp.width = 0;
            grid.addView(b, lp);
        }
        root.addView(grid);

        root.addView(label("שם המקום", dp));
        nameField = field(InputType.TYPE_CLASS_TEXT);
        nameField.setText(p.name);
        root.addView(nameField);

        int numType = InputType.TYPE_CLASS_TEXT; // allows "-", "." and pasting "lat, lon"
        root.addView(label("קו רוחב (Latitude) – צפון חיובי", dp));
        latField = field(numType);
        latField.setText(fmt(p.lat));
        root.addView(latField);

        root.addView(label("קו אורך (Longitude) – מזרח חיובי", dp));
        lonField = field(numType);
        lonField.setText(fmt(p.lon));
        root.addView(lonField);

        root.addView(label("אזור זמן", dp));
        tzIds = TimeZone.getAvailableIDs();
        Arrays.sort(tzIds);
        tzSpinner = new Spinner(this);
        tzSpinner.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, tzIds));
        root.addView(tzSpinner);
        selectTz(p.tzId);

        Button save = new Button(this);
        save.setText("שמירה");
        save.setTextSize(18);
        save.setOnClickListener(v -> save());
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = 20 * dp;
        root.addView(save, slp);

        ScrollView sv = new ScrollView(this);
        sv.addView(root);
        setContentView(sv);

        preview.post(this::refreshPreview);
    }

    private TextView label(String s, int dp) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, 14 * dp, 0, 2 * dp);
        return t;
    }

    private EditText field(int type) {
        EditText e = new EditText(this);
        e.setInputType(type);
        e.setSingleLine(true);
        e.setTextDirection(View.TEXT_DIRECTION_LOCALE);
        return e;
    }

    private static String fmt(double d) {
        return String.format(Locale.US, "%.4f", d);
    }

    private void selectTz(String id) {
        int i = Arrays.binarySearch(tzIds, id);
        if (i >= 0) tzSpinner.setSelection(i);
    }

    /** Reads the form. Returns null (and shows a message) if invalid. */
    private Prefs readForm(boolean showErrors) {
        String latText = latField.getText().toString().trim();
        Matcher m = Pattern.compile("(-?\\d+(?:\\.\\d+)?)\\s*[,;\\s]\\s*(-?\\d+(?:\\.\\d+)?)").matcher(latText);
        if (m.find()) { // pasted "lat, lon" into one field
            latField.setText(m.group(1));
            lonField.setText(m.group(2));
        }
        try {
            Prefs p = new Prefs();
            p.lat = Double.parseDouble(latField.getText().toString().trim());
            p.lon = Double.parseDouble(lonField.getText().toString().trim());
            if (Math.abs(p.lat) > 90 || Math.abs(p.lon) > 180) throw new NumberFormatException();
            p.name = nameField.getText().toString().trim();
            if (p.name.isEmpty()) p.name = "המיקום שלי";
            p.tzId = (String) tzSpinner.getSelectedItem();
            p.isSet = true;
            return p;
        } catch (NumberFormatException e) {
            if (showErrors) Toast.makeText(this, "קואורדינטות לא תקינות", Toast.LENGTH_LONG).show();
            return null;
        }
    }

    private void refreshPreview() {
        Prefs p = readForm(false);
        if (p == null) p = Prefs.load(this);
        int w = Math.max(preview.getWidth(), 600);
        int h = Math.round(w * 0.45f);
        preview.setImageBitmap(WidgetRenderer.render(w, h, p, System.currentTimeMillis()));
        preview.setBackgroundColor(Color.TRANSPARENT);
    }

    private void save() {
        Prefs p = readForm(true);
        if (p == null) return;
        p.save(this);
        refreshPreview();
        SunWidgetProvider.updateAll(this);
        Toast.makeText(this, "המיקום נשמר", Toast.LENGTH_SHORT).show();

        if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            SunWidgetProvider.updateWidget(this, AppWidgetManager.getInstance(this), widgetId);
            Intent result = new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId);
            setResult(RESULT_OK, result);
            finish();
        }
    }
}
