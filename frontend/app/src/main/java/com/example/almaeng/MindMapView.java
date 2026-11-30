package com.example.almaeng;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PointF;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Draws backend-provided concept nodes and relationships in a fixed, scrollable layout. */
public class MindMapView extends View {
    private static final String[] FALLBACK_HEADINGS = {
            "정의", "구성 요소", "진행 과정", "주요 특징",
            "예시", "활용", "관련 개념", "확인 질문"
    };
    private static final String[] FALLBACK_DETAILS = {
            "주제를 한 문장으로", "무엇으로 이루어질까?", "어떤 순서로 될까?", "무엇이 특별할까?",
            "주변에서 찾아보기", "어디에 쓸 수 있을까?", "함께 알아둘 말", "내 말로 설명해보기"
    };

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private String topic = "";
    private int depth = 5;
    private Typeface typeface;
    private MindmapData mindmapData;

    public MindMapView(Context context) {
        super(context);
        init();
    }

    public MindMapView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public MindMapView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        setLayerType(View.LAYER_TYPE_SOFTWARE, null);
    }

    public void setTypeface(Typeface typeface) {
        this.typeface = typeface;
        invalidate();
    }

    /** Shows the existing sample map while the backend request is in flight. */
    public void setConcept(String topic, int depth) {
        this.topic = topic == null ? "" : topic;
        this.depth = depth == 3 || depth == 8 ? depth : 5;
        this.mindmapData = null;
        requestLayout();
        invalidate();
    }

    public void setMindmap(MindmapData data) {
        this.mindmapData = data;
        if (data != null && data.sourceText != null && !data.sourceText.isEmpty()) {
            this.topic = data.sourceText;
        }
        requestLayout();
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int cardCount = mindmapData == null
                ? depth : Math.max(0, mindmapData.nodes.size() - 1);
        int rows = mindmapData == null ? (depth + 1) / 2 : (cardCount + 1) / 2;
        int desiredHeight = dp(rows == 0 ? 140 : 166 + rows * 188 + 20);
        int height = resolveSize(desiredHeight, heightMeasureSpec);
        setMeasuredDimension(width, height);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (mindmapData == null) {
            drawFallbackMap(canvas);
        } else {
            drawBackendMap(canvas, mindmapData);
        }
    }

    private void drawFallbackMap(Canvas canvas) {
        float width = getWidth();
        float centerX = width / 2f;
        float cardWidth = (width - dp(48)) / 2f;
        float cardHeight = dp(124);
        float firstTop = dp(166);
        float rowGap = dp(188);
        float leftCenter = dp(16) + cardWidth / 2f;
        float rightCenter = width - leftCenter;
        int rows = (depth + 1) / 2;

        drawFallbackConnectors(canvas, centerX, leftCenter, rightCenter,
                firstTop, rowGap, rows);
        drawRoot(canvas, centerX, dp(22), Math.min(width - dp(44), dp(290)),
                dp(62), topic, "");
        for (int i = 0; i < depth; i++) {
            int row = i / 2;
            int column = i % 2;
            float left = column == 0 ? dp(16) : width - dp(16) - cardWidth;
            drawCard(canvas, left, firstTop + row * rowGap, cardWidth, cardHeight,
                    FALLBACK_HEADINGS[i], FALLBACK_DETAILS[i], i);
        }
    }

    private void drawFallbackConnectors(Canvas canvas, float centerX, float leftCenter,
                                        float rightCenter, float firstTop, float rowGap,
                                        int rows) {
        float rootBottom = dp(84);
        float spineBottom = firstTop - dp(20) + (rows - 1) * rowGap;
        setupLinePaint();
        canvas.drawLine(centerX, rootBottom, centerX, spineBottom, paint);
        for (int row = 0; row < rows; row++) {
            float connectorY = firstTop - dp(20) + row * rowGap;
            int firstIndex = row * 2;
            boolean hasLeft = firstIndex < depth;
            boolean hasRight = firstIndex + 1 < depth;
            if (hasLeft && hasRight) {
                canvas.drawLine(leftCenter, connectorY, rightCenter, connectorY, paint);
            } else if (hasLeft) {
                canvas.drawLine(centerX, connectorY, leftCenter, connectorY, paint);
            }
            if (hasLeft) canvas.drawLine(leftCenter, connectorY,
                    leftCenter, firstTop + row * rowGap, paint);
            if (hasRight) canvas.drawLine(rightCenter, connectorY,
                    rightCenter, firstTop + row * rowGap, paint);
        }
        paint.setStyle(Paint.Style.FILL);
    }

    private void drawBackendMap(Canvas canvas, MindmapData data) {
        if (data.nodes.isEmpty()) return;
        float width = getWidth();
        float centerX = width / 2f;
        float rootTop = dp(22);
        float rootWidth = Math.min(width - dp(44), dp(290));
        float rootHeight = dp(62);
        float cardWidth = (width - dp(48)) / 2f;
        float cardHeight = dp(124);
        float firstTop = dp(166);
        float rowGap = dp(188);

        MindmapData.Node root = findRoot(data);
        List<MindmapData.Node> branches = new ArrayList<>();
        for (MindmapData.Node node : data.nodes) {
            if (node.id != root.id) branches.add(node);
        }

        Map<Long, RectF> boundsById = new LinkedHashMap<>();
        RectF rootBounds = new RectF(centerX - rootWidth / 2f, rootTop,
                centerX + rootWidth / 2f, rootTop + rootHeight);
        boundsById.put(root.id, rootBounds);

        for (int i = 0; i < branches.size(); i++) {
            int row = i / 2;
            int column = i % 2;
            float left = column == 0 ? dp(16) : width - dp(16) - cardWidth;
            float top = firstTop + row * rowGap;
            boundsById.put(branches.get(i).id,
                    new RectF(left, top, left + cardWidth, top + cardHeight));
        }

        drawBackendEdges(canvas, data.edges, boundsById);
        drawRoot(canvas, rootBounds.centerX(), rootBounds.top, rootBounds.width(),
                rootBounds.height(), root.conceptName, root.description);
        for (int i = 0; i < branches.size(); i++) {
            MindmapData.Node node = branches.get(i);
            RectF bounds = boundsById.get(node.id);
            drawCard(canvas, bounds.left, bounds.top, bounds.width(), bounds.height(),
                    node.conceptName, node.description, i);
        }
    }

    private MindmapData.Node findRoot(MindmapData data) {
        for (MindmapData.Node node : data.nodes) {
            if (node.conceptName.equalsIgnoreCase(topic)) return node;
        }
        Set<Long> targets = new HashSet<>();
        for (MindmapData.Edge edge : data.edges) targets.add(edge.targetNodeId);
        for (MindmapData.Node node : data.nodes) {
            if (!targets.contains(node.id)) return node;
        }
        return data.nodes.get(0);
    }

    private void drawBackendEdges(Canvas canvas, List<MindmapData.Edge> edges,
                                  Map<Long, RectF> boundsById) {
        setupLinePaint();
        Path path = new Path();
        for (MindmapData.Edge edge : edges) {
            RectF source = boundsById.get(edge.sourceNodeId);
            RectF target = boundsById.get(edge.targetNodeId);
            if (source == null || target == null) continue;

            PointF start = borderPoint(source, target.centerX(), target.centerY());
            PointF end = borderPoint(target, source.centerX(), source.centerY());
            float bend = Math.max(dp(18), Math.abs(end.y - start.y) * 0.35f);
            path.reset();
            path.moveTo(start.x, start.y);
            path.cubicTo(start.x, start.y + bend, end.x, end.y - bend, end.x, end.y);
            canvas.drawPath(path, paint);

            if (!edge.relationshipLabel.isEmpty()) {
                setupText(dp(9), Typeface.NORMAL, 0xFF6E685E);
                float labelY = target.top - dp(5);
                canvas.drawText(edge.relationshipLabel, target.centerX(), labelY, paint);
                setupLinePaint();
            }
        }
        paint.setStyle(Paint.Style.FILL);
    }

    private PointF borderPoint(RectF rect, float otherX, float otherY) {
        float dx = otherX - rect.centerX();
        float dy = otherY - rect.centerY();
        if (Math.abs(dx) < 0.01f && Math.abs(dy) < 0.01f) {
            return new PointF(rect.centerX(), rect.bottom);
        }
        float scaleX = Math.abs(dx) < 0.01f ? Float.MAX_VALUE
                : rect.width() / 2f / Math.abs(dx);
        float scaleY = Math.abs(dy) < 0.01f ? Float.MAX_VALUE
                : rect.height() / 2f / Math.abs(dy);
        float scale = Math.min(scaleX, scaleY);
        return new PointF(rect.centerX() + dx * scale, rect.centerY() + dy * scale);
    }

    private void setupLinePaint() {
        paint.setColor(0xFFB985CB);
        paint.setStrokeWidth(dp(2));
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
    }

    private void drawRoot(Canvas canvas, float centerX, float top, float width, float height,
                          String heading, String description) {
        box.set(centerX - width / 2f, top, centerX + width / 2f, top + height);
        paint.setColor(0xFFF9F5EC);
        paint.setStyle(Paint.Style.FILL);
        paint.setShadowLayer(dp(3), 0, dp(2), 0x33292821);
        canvas.drawRoundRect(box, dp(20), dp(20), paint);
        paint.clearShadowLayer();
        paint.setColor(0xFF292821);
        paint.setStrokeWidth(dp(1));
        paint.setStyle(Paint.Style.STROKE);
        canvas.drawRoundRect(box, dp(20), dp(20), paint);
        paint.setStyle(Paint.Style.FILL);

        setupText(dp(16), Typeface.BOLD, 0xFF292821);
        String rootLabel = heading == null || heading.isEmpty() ? topic : heading;
        drawWrapped(canvas, rootLabel, centerX, top + dp(26), width - dp(28), 2, dp(19));
    }

    private void drawCard(Canvas canvas, float left, float top, float width, float height,
                          String heading, String detail, int index) {
        box.set(left, top, left + width, top + height);
        paint.setColor(index % 2 == 0 ? 0xE6FFFDF8 : 0xDDF9F5EC);
        paint.setStyle(Paint.Style.FILL);
        paint.setShadowLayer(dp(2), 0, dp(2), 0x22292821);
        canvas.drawRoundRect(box, dp(16), dp(16), paint);
        paint.clearShadowLayer();
        paint.setColor(0xFFB985CB);
        paint.setStrokeWidth(dp(1.2f));
        paint.setStyle(Paint.Style.STROKE);
        canvas.drawRoundRect(box, dp(16), dp(16), paint);
        paint.setStyle(Paint.Style.FILL);

        paint.setColor(0xFFB985CB);
        canvas.drawCircle(left + dp(18), top + dp(18), dp(4), paint);
        setupText(dp(14), Typeface.BOLD, 0xFF292821);
        drawWrapped(canvas, heading, left + width / 2f, top + dp(48), width - dp(22), 1, dp(18));
        setupText(dp(11), Typeface.NORMAL, 0xFF6E685E);
        drawWrapped(canvas, detail, left + width / 2f, top + dp(78), width - dp(20), 2, dp(16));
    }

    private void setupText(float size, int style, int color) {
        paint.clearShadowLayer();
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        paint.setTextSize(size);
        paint.setTypeface(typeface == null ? Typeface.DEFAULT : Typeface.create(typeface, style));
        paint.setTextAlign(Paint.Align.CENTER);
    }

    private void drawWrapped(Canvas canvas, String text, float centerX, float baseline,
                             float maxWidth, int maxLines, float lineHeight) {
        if (text == null || text.isEmpty()) return;
        int start = 0;
        for (int line = 0; line < maxLines && start < text.length(); line++) {
            int count = paint.breakText(text, start, text.length(), true, maxWidth, null);
            if (count <= 0) break;
            int end = start + count;
            if (end < text.length() && line < maxLines - 1) {
                int space = text.lastIndexOf(' ', end);
                if (space >= start) end = space;
            }
            String part = text.substring(start, end).trim();
            if (end < text.length() && line == maxLines - 1) part += "…";
            canvas.drawText(part, centerX, baseline + line * lineHeight, paint);
            start = Math.max(end, start + 1);
            while (start < text.length() && text.charAt(start) == ' ') start++;
        }
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
