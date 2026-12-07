package com.example.almaeng;

import android.content.Context;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.Editable;
import android.text.SpannableString;
import android.text.TextWatcher;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.res.ResourcesCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

public class MainActivity extends AppCompatActivity {
    private static final String SETTINGS = "almaeng_settings";
    private static final String DEFAULT_DEPTH = "default_depth";

    private enum Screen { HOME, MAP, MENU, SETTINGS }

    private Typeface gowun;
    private Typeface gochi;
    private int selectedDepth = 5;
    private Screen currentScreen = Screen.HOME;
    private Screen settingsReturnScreen = Screen.HOME;
    private String currentTopic;
    private String draftTopic = "";
    private int mapRequestId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        gowun = ResourcesCompat.getFont(this, R.font.gowun_dodum);
        gochi = ResourcesCompat.getFont(this, R.font.gochi_hand);
        selectedDepth = getSharedPreferences(SETTINGS, MODE_PRIVATE)
                .getInt(DEFAULT_DEPTH, 5);
        showHomeScreen();
    }

    private void showHomeScreen() {
        currentScreen = Screen.HOME;
        setContentView(R.layout.activity_main);
        setupWindow(findViewById(R.id.main));
        applyFonts();
        setHeroTitle();
        setupDepthButtons();

        EditText topicInput = findViewById(R.id.topicInput);
        topicInput.setText(draftTopic);
        TextView emptyMessage = findViewById(R.id.homeEmptyMessage);
        topicInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                draftTopic = s.toString();
                if (!s.toString().trim().isEmpty()) emptyMessage.setVisibility(View.GONE);
            }
            @Override public void afterTextChanged(Editable s) { }
        });

        findViewById(R.id.menuButton).setOnClickListener(view -> showMenuScreen());
        findViewById(R.id.settingsButton).setOnClickListener(view -> showSettingsScreen());
        findViewById(R.id.drawMapButton).setOnClickListener(view -> {
            String topic = topicInput.getText().toString().trim();
            if (topic.isEmpty()) {
                emptyMessage.setVisibility(View.VISIBLE);
                topicInput.requestFocus();
                return;
            }
            currentTopic = topic;
            draftTopic = topic;
            InputMethodManager keyboard = (InputMethodManager)
                    getSystemService(Context.INPUT_METHOD_SERVICE);
            if (keyboard != null) {
                keyboard.hideSoftInputFromWindow(topicInput.getWindowToken(), 0);
            }
            showMapScreen();
        });
    }

    private void showMapScreen() {
        currentScreen = Screen.MAP;
        setContentView(R.layout.activity_map);
        setupWindow(findViewById(R.id.mapRoot));

        TextView topicTitle = findViewById(R.id.mapTopic);
        topicTitle.setText(currentTopic);
        if (gowun != null) topicTitle.setTypeface(gowun, Typeface.BOLD);
        findViewById(R.id.mapBackButton).setOnClickListener(view -> showHomeScreen());

        MindMapView mindMap = findViewById(R.id.mindMapView);
        mindMap.setTypeface(gowun);
        mindMap.setConcept(currentTopic, selectedDepth);
        showMapLoading();

        int requestId = ++mapRequestId;
        String requestedTopic = currentTopic;
        MindmapApiClient.createMindmap(requestedTopic, selectedDepth,
                new MindmapApiClient.Callback() {
                    @Override
                    public void onSuccess(MindmapData data) {
                        runOnUiThread(() -> {
                            if (currentScreen == Screen.MAP && requestId == mapRequestId) {
                                if (data.nodes.isEmpty()) {
                                    showMapEmpty();
                                    return;
                                }
                                mindMap.setMindmap(data);
                                findViewById(R.id.mapScroll).setVisibility(View.VISIBLE);
                                findViewById(R.id.mapStatusPanel).setVisibility(View.GONE);
                            }
                        });
                    }

                    @Override
                    public void onFailure(String message) {
                        runOnUiThread(() -> {
                            if (currentScreen == Screen.MAP && requestId == mapRequestId) {
                                showMapError(message);
                            }
                        });
                    }
                });
        findViewById(R.id.mapStatusAction).setOnClickListener(view -> requestMapAgain());
    }

    private void requestMapAgain() {
        showMapScreen();
    }

    private void showMapLoading() {
        findViewById(R.id.mapScroll).setVisibility(View.GONE);
        findViewById(R.id.mapRetryProgress).setVisibility(View.VISIBLE);
        findViewById(R.id.mapStatusAction).setVisibility(View.GONE);
        TextView message = findViewById(R.id.mapStatusMessage);
        message.setText(R.string.map_loading);
        findViewById(R.id.mapStatusPanel).setVisibility(View.VISIBLE);
    }

    private void showMapError(String detail) {
        findViewById(R.id.mapRetryProgress).setVisibility(View.GONE);
        TextView message = findViewById(R.id.mapStatusMessage);
        message.setText(detail == null || detail.trim().isEmpty()
                ? getString(R.string.map_error) : getString(R.string.map_error_detail, detail));
        TextView action = findViewById(R.id.mapStatusAction);
        action.setText(R.string.map_retry);
        action.setVisibility(View.VISIBLE);
        findViewById(R.id.mapStatusPanel).setVisibility(View.VISIBLE);
    }

    private void showMapEmpty() {
        findViewById(R.id.mapRetryProgress).setVisibility(View.GONE);
        TextView message = findViewById(R.id.mapStatusMessage);
        message.setText(R.string.map_empty);
        TextView action = findViewById(R.id.mapStatusAction);
        action.setText(R.string.map_new_topic);
        action.setOnClickListener(view -> showHomeScreen());
        action.setVisibility(View.VISIBLE);
        findViewById(R.id.mapScroll).setVisibility(View.GONE);
        findViewById(R.id.mapStatusPanel).setVisibility(View.VISIBLE);
    }

    private void showMenuScreen() {
        currentScreen = Screen.MENU;
        setContentView(R.layout.activity_menu);
        setupWindow(findViewById(R.id.menuRoot));
        TextView brand = findViewById(R.id.menuBrand);
        if (gowun != null) brand.setTypeface(gowun, Typeface.BOLD);
        TextView mark = findViewById(R.id.menuBrandMark);
        if (gochi != null) mark.setTypeface(gochi);
        findViewById(R.id.menuBackButton).setOnClickListener(view -> showHomeScreen());
        findViewById(R.id.menuHomeButton).setOnClickListener(view -> showHomeScreen());
        findViewById(R.id.menuSettingsButton).setOnClickListener(view -> showSettingsScreen());
    }

    private void showSettingsScreen() {
        settingsReturnScreen = currentScreen;
        currentScreen = Screen.SETTINGS;
        setContentView(R.layout.activity_settings);
        setupWindow(findViewById(R.id.settingsRoot));
        TextView title = findViewById(R.id.settingsTitle);
        if (gowun != null) title.setTypeface(gowun, Typeface.BOLD);
        findViewById(R.id.settingsBackButton).setOnClickListener(view -> returnFromSettings());
        setupSettingsDepthOption(R.id.settingsDepth3, 3);
        setupSettingsDepthOption(R.id.settingsDepth5, 5);
        setupSettingsDepthOption(R.id.settingsDepth8, 8);
        TextView version = findViewById(R.id.settingsVersion);
        if (gochi != null) version.setTypeface(gochi);
        updateSettingsDepths();
    }

    private void setupSettingsDepthOption(int id, int depth) {
        findViewById(id).setOnClickListener(view -> {
            selectedDepth = depth;
            getSharedPreferences(SETTINGS, MODE_PRIVATE).edit()
                    .putInt(DEFAULT_DEPTH, depth).apply();
            updateSettingsDepths();
        });
    }

    private void updateSettingsDepths() {
        updateDepthAppearance((TextView) findViewById(R.id.settingsDepth3), selectedDepth == 3);
        updateDepthAppearance((TextView) findViewById(R.id.settingsDepth5), selectedDepth == 5);
        updateDepthAppearance((TextView) findViewById(R.id.settingsDepth8), selectedDepth == 8);
    }

    private void returnFromSettings() {
        if (settingsReturnScreen == Screen.MENU) showMenuScreen();
        else showHomeScreen();
    }

    private void setupWindow(View root) {
        root.setBackground(new PaperGridDrawable(this));
        WindowCompat.getInsetsController(getWindow(), root)
                .setAppearanceLightStatusBars(true);
        WindowCompat.getInsetsController(getWindow(), root)
                .setAppearanceLightNavigationBars(true);
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            Insets keyboard = insets.getInsets(WindowInsetsCompat.Type.ime());
            view.setPadding(bars.left, bars.top, bars.right,
                    Math.max(bars.bottom, keyboard.bottom));
            return insets;
        });
    }

    private void applyFonts() {
        TextView brandMark = findViewById(R.id.brandMark);
        TextView wordmark = (TextView) ((android.widget.LinearLayout)
                findViewById(R.id.wordmark)).getChildAt(1);
        TextView kicker = findViewById(R.id.homeKicker);
        TextView depthLabel = findViewById(R.id.depthLabel);
        EditText topicInput = findViewById(R.id.topicInput);

        if (gowun != null) {
            wordmark.setTypeface(gowun, Typeface.BOLD);
            depthLabel.setTypeface(gowun);
            topicInput.setTypeface(gowun);
        }
        if (gochi != null) {
            brandMark.setTypeface(gochi);
            kicker.setTypeface(gochi);
            ((TextView) findViewById(R.id.depth3)).setTypeface(gochi);
            ((TextView) findViewById(R.id.depth5)).setTypeface(gochi);
            ((TextView) findViewById(R.id.depth8)).setTypeface(gochi);
        }
    }

    private void setHeroTitle() {
        TextView title = findViewById(R.id.heroTitle);
        if (gowun != null) title.setTypeface(gowun);
        String text = getString(R.string.home_title);
        SpannableString styled = new SpannableString(text);
        int highlightStart = text.indexOf('\n') + 1;
        if (highlightStart > 0 && highlightStart < text.length()) {
            styled.setSpan(new ScribbleHighlightSpan(gowun,
                            getResources().getDisplayMetrics().density),
                    highlightStart, text.length(), SpannableString.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        title.setText(styled);
    }

    private void setupDepthButtons() {
        setDepthOption(R.id.depth3, 3);
        setDepthOption(R.id.depth5, 5);
        setDepthOption(R.id.depth8, 8);
    }

    private void setDepthOption(int viewId, int depth) {
        TextView option = findViewById(viewId);
        updateDepthAppearance(option, depth == selectedDepth);
        option.setOnClickListener(view -> {
            selectedDepth = depth;
            getSharedPreferences(SETTINGS, MODE_PRIVATE).edit()
                    .putInt(DEFAULT_DEPTH, depth).apply();
            updateDepthAppearance((TextView) findViewById(R.id.depth3), depth == 3);
            updateDepthAppearance((TextView) findViewById(R.id.depth5), depth == 5);
            updateDepthAppearance((TextView) findViewById(R.id.depth8), depth == 8);
        });
    }

    private void updateDepthAppearance(TextView option, boolean active) {
        option.setBackgroundResource(active
                ? R.drawable.bg_depth_active : R.drawable.bg_depth_inactive);
        option.setTextColor(active ? getColor(R.color.ink) : getColor(R.color.ink_soft));
    }

    @Override
    public void onBackPressed() {
        switch (currentScreen) {
            case MAP:
            case MENU:
                showHomeScreen();
                break;
            case SETTINGS:
                returnFromSettings();
                break;
            default:
                super.onBackPressed();
        }
    }
}
