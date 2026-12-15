package com.example.almaeng;

import android.app.Dialog;
import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Build;
import android.text.Editable;
import android.text.SpannableString;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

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
    private static final int REQUEST_LOCAL_NETWORK = 4101;

    private enum Screen { HOME, MAP, MENU, SETTINGS }

    private Typeface gowun;
    private Typeface gochi;
    private int selectedDepth = 5;
    private Screen currentScreen = Screen.HOME;
    private Screen settingsReturnScreen = Screen.HOME;
    private String currentTopic;
    private String draftTopic = "";
    private int mapRequestId;
    private long activeQuizNodeId;
    private Dialog quizDialog;
    private QuizApiClient.Question activeQuestion;
    private QuizApiClient.Option selectedQuizOption;
    private QuizApiClient.AttemptResult quizAttemptResult;
    private boolean quizSubmitting;
    private Dialog menuDialog;
    private MindmapData currentMindmapData;
    private final Map<Long, String> mapStatusOverrides = new HashMap<>();
    private Long activeMapId;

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

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
                                           int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQUEST_LOCAL_NETWORK) return;

        if (grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            if (activeMapId == null) requestNewMap();
            else requestSavedMap(activeMapId);
        } else {
            showMapError("개념지도를 불러오려면 로컬 네트워크 접근을 허용해 주세요.");
        }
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
        activeMapId = null;
        prepareMapScreen();
        if (ensureLocalNetworkPermission()) requestNewMap();
    }

    private void openSavedMap(long mapId, String title) {
        currentTopic = title;
        activeMapId = mapId;
        prepareMapScreen();
        if (ensureLocalNetworkPermission()) requestSavedMap(mapId);
    }

    private void prepareMapScreen() {
        currentScreen = Screen.MAP;
        setContentView(R.layout.activity_map);
        setupWindow(findViewById(R.id.mapRoot));

        TextView topicTitle = findViewById(R.id.mapTopic);
        topicTitle.setText(currentTopic);
        if (gowun != null) topicTitle.setTypeface(gowun, Typeface.BOLD);
        findViewById(R.id.mapBackButton).setOnClickListener(view -> showHomeScreen());

        MindMapView mindMap = findViewById(R.id.mindMapView);
        currentMindmapData = null;
        mapStatusOverrides.clear();
        updateMapUnderstanding();
        mindMap.setTypeface(gowun);
        mindMap.setConcept(currentTopic, selectedDepth);
        mindMap.setOnNodeClickListener(this::showConceptQuiz);
        showMapLoading();

        findViewById(R.id.mapStatusAction).setOnClickListener(view -> requestMapAgain());
    }

    private boolean ensureLocalNetworkPermission() {
        if (Build.VERSION.SDK_INT >= 37
                && checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_LOCAL_NETWORK},
                    REQUEST_LOCAL_NETWORK);
            return false;
        }
        return true;
    }

    private void requestNewMap() {
        showMapLoading();
        int requestId = ++mapRequestId;
        String requestedTopic = currentTopic;
        MindmapApiClient.createMindmap(requestedTopic, selectedDepth,
                new MindmapApiClient.Callback() {
                    @Override
                    public void onSuccess(MindmapData data) {
                        runOnUiThread(() -> {
                            if (currentScreen != Screen.MAP || requestId != mapRequestId) return;
                            if (data.mapId > 0) activeMapId = data.mapId;
                            displayMap(data);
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
    }

    private void requestSavedMap(long mapId) {
        showMapLoading();
        int requestId = ++mapRequestId;
        MindmapApiClient.getMindmap(mapId, new MindmapApiClient.MapCallback() {
            @Override public void onSuccess(MindmapData data) {
                runOnUiThread(() -> {
                    if (currentScreen == Screen.MAP && requestId == mapRequestId) displayMap(data);
                });
            }
            @Override public void onFailure(String message) {
                runOnUiThread(() -> {
                    if (currentScreen == Screen.MAP && requestId == mapRequestId) showMapError(message);
                });
            }
        });
    }

    private void displayMap(MindmapData data) {
        if (data.nodes.isEmpty()) {
            showMapEmpty();
            return;
        }
        MindMapView mindMap = findViewById(R.id.mindMapView);
        mindMap.setMindmap(data);
        currentMindmapData = data;
        mapStatusOverrides.clear();
        updateMapUnderstanding();
        findViewById(R.id.mapScroll).setVisibility(View.VISIBLE);
        findViewById(R.id.mapStatusPanel).setVisibility(View.GONE);
    }

    private void requestMapAgain() {
        if (activeMapId == null) requestNewMap();
        else requestSavedMap(activeMapId);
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

    private void showConceptQuiz(MindmapData.Node node) {
        if (node == null || isFinishing()) return;

        Dialog dialog = new Dialog(this);
        quizDialog = dialog;
        activeQuizNodeId = node.id;
        activeQuestion = null;
        selectedQuizOption = null;
        quizAttemptResult = null;
        quizSubmitting = false;

        View content = LayoutInflater.from(this)
                .inflate(R.layout.dialog_concept_quiz, null, false);
        dialog.setContentView(content);
        dialog.setCanceledOnTouchOutside(true);
        dialog.setOnDismissListener(ignored -> {
            if (quizDialog == dialog) quizDialog = null;
            activeQuizNodeId = 0;
            activeQuestion = null;
            selectedQuizOption = null;
            quizAttemptResult = null;
            quizSubmitting = false;
        });

        TextView title = content.findViewById(R.id.quizConceptTitle);
        TextView description = content.findViewById(R.id.quizDescription);
        TextView question = content.findViewById(R.id.quizQuestion);
        TextView status = content.findViewById(R.id.quizStatus);
        TextView result = content.findViewById(R.id.quizResult);
        TextView submit = content.findViewById(R.id.quizSubmitButton);
        TextView close = content.findViewById(R.id.quizCloseButton);
        ProgressBar progress = content.findViewById(R.id.quizProgress);
        LinearLayout options = content.findViewById(R.id.quizOptions);

        title.setText(node.conceptName);
        description.setText(node.description == null || node.description.trim().isEmpty()
                ? "이 개념의 설명을 확인해 보세요." : node.description);
        if (gowun != null) {
            title.setTypeface(gowun, Typeface.BOLD);
            description.setTypeface(gowun);
            question.setTypeface(gowun, Typeface.BOLD);
            status.setTypeface(gowun);
            result.setTypeface(gowun);
            submit.setTypeface(gowun, Typeface.BOLD);
        }
        if (gochi != null) {
            ((TextView) content.findViewById(R.id.quizKicker)).setTypeface(gochi);
        }

        close.setOnClickListener(view -> dialog.dismiss());
        submit.setOnClickListener(view -> submitQuizAnswer(dialog, content));
        showQuizLoading(content, "퀴즈를 불러오고 있어요.");

        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams attributes = window.getAttributes();
            attributes.gravity = Gravity.BOTTOM;
            attributes.dimAmount = 0.38f;
            window.setAttributes(attributes);
        }
        dialog.show();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }

        loadQuiz(node, dialog, content);
    }

    private void loadQuiz(MindmapData.Node node, Dialog dialog, View content) {
        QuizApiClient.getQuestions(node.id, new QuizApiClient.QuestionsCallback() {
            @Override
            public void onSuccess(java.util.List<QuizApiClient.Question> questions) {
                runOnUiThread(() -> {
                    if (!dialog.isShowing()) return;
                    ProgressBar progress = content.findViewById(R.id.quizProgress);
                    TextView status = content.findViewById(R.id.quizStatus);
                    if (questions == null || questions.isEmpty()) {
                        showQuizRetry(node, dialog, content);
                        return;
                    }
                    showQuizQuestion(dialog, content, questions.get(0));
                });
            }

            @Override
            public void onFailure(String message) {
                runOnUiThread(() -> {
                    if (!dialog.isShowing()) return;
                    showQuizRetry(node, dialog, content);
                });
            }
        });
    }

    private void showQuizRetry(MindmapData.Node node, Dialog dialog, View content) {
        showQuizLoading(content, "퀴즈를 준비하지 못했어요. 잠시 후 다시 시도해 주세요.");
        TextView retry = content.findViewById(R.id.quizSubmitButton);
        retry.setText("다시 시도하기");
        retry.setEnabled(true);
        retry.setAlpha(1f);
        retry.setVisibility(View.VISIBLE);
        retry.setOnClickListener(view -> {
            showQuizLoading(content, "퀴즈를 불러오고 있어요.");
            loadQuiz(node, dialog, content);
        });
    }

    private void showQuizLoading(View content, String message) {
        content.findViewById(R.id.quizProgress).setVisibility(View.GONE);
        TextView status = content.findViewById(R.id.quizStatus);
        status.setText(message);
        status.setVisibility(View.VISIBLE);
        content.findViewById(R.id.quizQuestion).setVisibility(View.GONE);
        content.findViewById(R.id.quizOptions).setVisibility(View.GONE);
        content.findViewById(R.id.quizResult).setVisibility(View.GONE);
        content.findViewById(R.id.quizSubmitButton).setVisibility(View.GONE);
        if (message.equals("퀴즈를 불러오고 있어요.")) {
            content.findViewById(R.id.quizProgress).setVisibility(View.VISIBLE);
        }
    }

    private void showQuizQuestion(Dialog dialog, View content,
                                  QuizApiClient.Question question) {
        activeQuestion = question;
        selectedQuizOption = null;
        quizAttemptResult = null;
        quizSubmitting = false;

        content.findViewById(R.id.quizProgress).setVisibility(View.GONE);
        content.findViewById(R.id.quizStatus).setVisibility(View.GONE);
        TextView questionText = content.findViewById(R.id.quizQuestion);
        questionText.setText(question.text);
        questionText.setVisibility(View.VISIBLE);

        LinearLayout options = content.findViewById(R.id.quizOptions);
        options.removeAllViews();
        options.setVisibility(View.VISIBLE);
        for (int index = 0; index < question.options.size(); index++) {
            QuizApiClient.Option option = question.options.get(index);
            View row = LayoutInflater.from(this)
                    .inflate(R.layout.item_quiz_option, options, false);
            TextView number = row.findViewById(R.id.quizOptionNumber);
            TextView text = row.findViewById(R.id.quizOptionText);
            TextView check = row.findViewById(R.id.quizOptionCheck);
            number.setText(String.valueOf(index + 1));
            text.setText(option.text);
            if (gowun != null) text.setTypeface(gowun);
            row.setOnClickListener(view -> {
                if (quizAttemptResult != null && quizAttemptResult.correct) return;
                selectedQuizOption = option;
                quizAttemptResult = null;
                updateQuizOptionSelection(options);
                content.findViewById(R.id.quizResult).setVisibility(View.GONE);
                updateQuizSubmit(content);
            });
            options.addView(row);
        }

        TextView result = content.findViewById(R.id.quizResult);
        result.setVisibility(View.GONE);
        TextView submit = content.findViewById(R.id.quizSubmitButton);
        submit.setOnClickListener(view -> submitQuizAnswer(dialog, content));
        submit.setVisibility(question.options.isEmpty() ? View.GONE : View.VISIBLE);
        updateQuizOptionSelection(options);
        updateQuizSubmit(content);
    }

    private void updateQuizOptionSelection(LinearLayout options) {
        for (int index = 0; index < options.getChildCount(); index++) {
            View row = options.getChildAt(index);
            boolean selected = selectedQuizOption != null
                    && index < activeQuestion.options.size()
                    && activeQuestion.options.get(index).id == selectedQuizOption.id;
            row.setSelected(selected);
            row.findViewById(R.id.quizOptionNumber).setSelected(selected);
            row.findViewById(R.id.quizOptionCheck).setVisibility(
                    selected ? View.VISIBLE : View.GONE);
        }
    }

    private void updateQuizSubmit(View content) {
        TextView submit = content.findViewById(R.id.quizSubmitButton);
        if (quizSubmitting) {
            submit.setText("확인 중...");
            submit.setEnabled(false);
            submit.setAlpha(0.65f);
        } else if (quizAttemptResult != null && quizAttemptResult.correct) {
            submit.setText("완료하기     ›");
            submit.setEnabled(true);
            submit.setAlpha(1f);
        } else {
            submit.setText("정답 확인하기     ›");
            submit.setEnabled(selectedQuizOption != null);
            submit.setAlpha(selectedQuizOption == null ? 0.42f : 1f);
        }
    }

    private void submitQuizAnswer(Dialog dialog, View content) {
        if (quizAttemptResult != null && quizAttemptResult.correct) {
            dialog.dismiss();
            return;
        }
        if (activeQuestion == null || selectedQuizOption == null || quizSubmitting) return;

        quizSubmitting = true;
        updateQuizSubmit(content);
        QuizApiClient.submitAnswer(activeQuestion.id, selectedQuizOption.id,
                new QuizApiClient.AttemptCallback() {
                    @Override
                    public void onSuccess(QuizApiClient.AttemptResult response) {
                        runOnUiThread(() -> {
                            if (!dialog.isShowing()) return;
                            quizSubmitting = false;
                            quizAttemptResult = response;
                            if (activeQuizNodeId > 0) {
                                mapStatusOverrides.put(activeQuizNodeId, response.learningStatus);
                                MindMapView mapView = findViewById(R.id.mindMapView);
                                if (mapView != null) {
                                    mapView.updateLearningStatus(
                                            activeQuizNodeId, response.learningStatus);
                                }
                                updateMapUnderstanding();
                            }
                            TextView result = content.findViewById(R.id.quizResult);
                            String message = response.correct
                                    ? "정답이에요. 이제 이 알맹이는 내 것이에요!"
                                    : "아쉬워요. 정답은 " + response.correctOptionText + "예요.";
                            if (response.explanation != null
                                    && !response.explanation.trim().isEmpty()) {
                                message += "\n" + response.explanation;
                            }
                            result.setText(message);
                            result.setTextColor(Color.rgb(41, 40, 33));
                            GradientDrawable background = new GradientDrawable();
                            background.setColor(Color.parseColor(response.correct
                                    ? "#59A9C6AD" : "#4DE3A097"));
                            background.setCornerRadius(dp(12));
                            result.setBackground(background);
                            result.setVisibility(View.VISIBLE);
                            updateQuizSubmit(content);
                        });
                    }

                    @Override
                    public void onFailure(String message) {
                        runOnUiThread(() -> {
                            if (!dialog.isShowing()) return;
                            quizSubmitting = false;
                            showQuizLoading(content, "답안을 제출하지 못했어요.\n" + message);
                        });
                    }
                });
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void updateMapUnderstanding() {
        if (findViewById(R.id.mapUnderstandingPercent) == null) return;
        int understood = 0, review = 0, unchecked = 0;
        if (currentMindmapData != null && !currentMindmapData.nodes.isEmpty()) {
            MindmapData.Node root = currentMindmapData.nodes.get(0);
            Set<Long> targets = new HashSet<>();
            for (MindmapData.Edge edge : currentMindmapData.edges) targets.add(edge.targetNodeId);
            for (MindmapData.Node node : currentMindmapData.nodes) {
                if (node.conceptName.equalsIgnoreCase(currentMindmapData.sourceText)) { root = node; break; }
            }
            if (!root.conceptName.equalsIgnoreCase(currentMindmapData.sourceText)) {
                for (MindmapData.Node node : currentMindmapData.nodes) {
                    if (!targets.contains(node.id)) { root = node; break; }
                }
            }
            for (MindmapData.Node node : currentMindmapData.nodes) {
                if (node.id == root.id) continue;
                String status = mapStatusOverrides.containsKey(node.id)
                        ? mapStatusOverrides.get(node.id) : node.learningStatus;
                if ("UNDERSTOOD".equals(status)) understood++;
                else if ("NEEDS_REVIEW".equals(status)) review++;
                else unchecked++;
            }
        }
        int total = understood + review + unchecked;
        int percent = total == 0 ? 0 : Math.round(100f * understood / total);
        TextView value = findViewById(R.id.mapUnderstandingPercent);
        value.setText(percent + "%");
        ((ProgressBar) findViewById(R.id.mapUnderstandingProgress)).setProgress(percent);
        ((TextView) findViewById(R.id.mapUnderstoodCount)).setText("● " + understood);
        ((TextView) findViewById(R.id.mapReviewCount)).setText("● " + review);
        ((TextView) findViewById(R.id.mapUncheckedCount)).setText("● " + unchecked);
    }

    private void showMenuScreen() {
        currentScreen = Screen.MENU;
        Dialog dialog = new Dialog(this);
        menuDialog = dialog;
        dialog.setContentView(R.layout.activity_menu);
        TextView brand = dialog.findViewById(R.id.menuBrand);
        if (gowun != null) brand.setTypeface(gowun, Typeface.BOLD);
        TextView mark = dialog.findViewById(R.id.menuBrandMark);
        if (gochi != null) mark.setTypeface(gochi);
        dialog.findViewById(R.id.menuBackButton).setOnClickListener(view -> dialog.dismiss());
        dialog.setOnDismissListener(ignored -> {
            if (menuDialog == dialog) menuDialog = null;
            if (currentScreen == Screen.MENU) currentScreen = Screen.HOME;
        });
        loadSavedMaps(dialog);

        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams params = window.getAttributes();
            params.gravity = Gravity.START;
            params.width = Math.min(dp(340), getResources().getDisplayMetrics().widthPixels);
            params.height = WindowManager.LayoutParams.MATCH_PARENT;
            params.dimAmount = 0.28f;
            window.setAttributes(params);
        }
        dialog.show();
        if (window != null) window.setLayout(
                Math.min(dp(340), getResources().getDisplayMetrics().widthPixels),
                WindowManager.LayoutParams.MATCH_PARENT);
    }

    private void addSavedMapRow(Dialog dialog, LinearLayout list, MindmapApiClient.SavedMap map) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundResource(R.drawable.bg_input_card);

        TextView title = new TextView(this);
        title.setText(map.title + "   ›");
        title.setTextColor(getColor(R.color.ink));
        title.setTextSize(14);
        title.setMaxLines(2);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        title.setPadding(dp(16), dp(16), dp(8), dp(16));
        if (gowun != null) title.setTypeface(gowun, Typeface.BOLD);
        title.setOnClickListener(view -> {
            dialog.dismiss();
            openSavedMap(map.mapId, map.title);
        });
        row.addView(title, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));

        TextView delete = new TextView(this);
        delete.setText("삭제");
        delete.setTextColor(getColor(R.color.ink_soft));
        delete.setTextSize(13);
        delete.setGravity(Gravity.CENTER);
        delete.setContentDescription(map.title + " 삭제");
        delete.setOnClickListener(view -> confirmDeleteMap(dialog, map));
        row.addView(delete, new LinearLayout.LayoutParams(dp(54), dp(48)));

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(8);
        list.addView(row, params);
    }

    private void confirmDeleteMap(Dialog dialog, MindmapApiClient.SavedMap map) {
        new android.app.AlertDialog.Builder(this)
                .setTitle("개념지도를 삭제할까요?")
                .setMessage("“" + map.title + "” 지도를 삭제하면 되돌릴 수 없어요.")
                .setNegativeButton("취소", null)
                .setPositiveButton("삭제", (ignored, which) -> {
                    MindmapApiClient.deleteMindmap(map.mapId, new MindmapApiClient.DeleteCallback() {
                        @Override public void onSuccess() {
                            runOnUiThread(() -> {
                                if (dialog.isShowing()) loadSavedMaps(dialog);
                            });
                        }

                        @Override public void onFailure(String detail) {
                            runOnUiThread(() -> {
                                if (dialog.isShowing()) {
                                    new android.app.AlertDialog.Builder(MainActivity.this)
                                            .setMessage("개념지도를 삭제하지 못했어요.")
                                            .setPositiveButton("확인", null).show();
                                }
                            });
                        }
                    });
                }).show();
    }

    private void loadSavedMaps(Dialog dialog) {
        LinearLayout list = dialog.findViewById(R.id.savedMapsList);
        TextView message = dialog.findViewById(R.id.savedMapsMessage);
        list.removeAllViews();
        message.setText("저장된 지도를 불러오는 중이에요.");
        message.setVisibility(View.VISIBLE);
        MindmapApiClient.getSavedMaps(new MindmapApiClient.SavedMapsCallback() {
            @Override public void onSuccess(java.util.List<MindmapApiClient.SavedMap> maps) {
                runOnUiThread(() -> {
                    if (!dialog.isShowing()) return;
                    list.removeAllViews();
                    if (maps.isEmpty()) {
                        message.setText("아직 만든 개념지도가 없어요. 홈에서 주제를 입력해 보세요.");
                        return;
                    }
                    message.setVisibility(View.GONE);
                    for (MindmapApiClient.SavedMap map : maps) {
                        addSavedMapRow(dialog, list, map);
                    }
                });
            }

            @Override public void onFailure(String detail) {
                runOnUiThread(() -> {
                    if (dialog.isShowing()) {
                        message.setText("저장 목록을 불러오지 못했어요.");
                    }
                });
            }
        });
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
